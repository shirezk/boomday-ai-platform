import { onBeforeUnmount, ref } from 'vue'

/**
 * 浏览器录音 + VAD 切句 + WAV 编码。
 * MiMo ASR 只接受 wav/mp3，因此这里统一输出 16kHz、单声道、16bit WAV。
 */

const TARGET_SAMPLE_RATE = 16000
const FRAME_MS = 20
const PRE_ROLL_FRAMES = 15 // 300ms
const MIN_SPEECH_MS = 300
const SILENCE_FRAMES = 30 // 600ms
const MAX_SPEECH_FRAMES = 750 // 15s
const CALIBRATION_FRAMES = 15 // 300ms 噪声底校准

const WORKLET_SOURCE = `
class VoiceCaptureProcessor extends AudioWorkletProcessor {
  constructor() {
    super()
    this.buffer = []
    this.target = Math.max(1, Math.round(sampleRate * 0.02))
  }
  process(inputs) {
    const channel = inputs[0] && inputs[0][0]
    if (!channel || channel.length === 0) return true
    for (let i = 0; i < channel.length; i += 1) this.buffer.push(channel[i])
    while (this.buffer.length >= this.target) {
      const frame = this.buffer.slice(0, this.target)
      this.buffer = this.buffer.slice(this.target)
      this.port.postMessage(new Float32Array(frame))
    }
    return true
  }
}
registerProcessor('voice-capture', VoiceCaptureProcessor)
`

export function useVoiceRecorder({ onUtterance, onSpeechStart, onLevel, onError } = {}) {
  const supported = ref(
    typeof navigator !== 'undefined' &&
      !!navigator.mediaDevices &&
      !!navigator.mediaDevices.getUserMedia &&
      typeof window !== 'undefined' &&
      typeof window.AudioWorkletNode !== 'undefined'
  )
  const recording = ref(false)
  const state = ref('idle') // idle | listening | speech
  const level = ref(0)

  let audioContext = null
  let mediaStream = null
  let sourceNode = null
  let workletNode = null
  let silentGain = null
  let workletUrl = ''
  let noiseFloor = 0
  let calibratedFrames = 0
  let consecutiveVoice = 0
  let silenceFrames = 0
  let speechSamples = 0
  let preRoll = []
  let parts = []
  let thresholdBoost = 1
  let cooldownUntil = 0

  const resetSpeech = () => {
    consecutiveVoice = 0
    silenceFrames = 0
    speechSamples = 0
    preRoll = []
    parts = []
  }

  const computeRms = (frame) => {
    let sum = 0
    for (let i = 0; i < frame.length; i += 1) {
      sum += frame[i] * frame[i]
    }
    return Math.sqrt(sum / Math.max(1, frame.length))
  }

  const floatToPcm16 = (frame) => {
    const out = new Int16Array(frame.length)
    for (let i = 0; i < frame.length; i += 1) {
      const value = Math.max(-1, Math.min(1, frame[i]))
      out[i] = value < 0 ? Math.round(value * 0x8000) : Math.round(value * 0x7fff)
    }
    return out
  }

  const downsampleToPcm16 = (frame, inputRate) => {
    if (!inputRate || Math.abs(inputRate - TARGET_SAMPLE_RATE) < 1) {
      return floatToPcm16(frame)
    }
    const ratio = inputRate / TARGET_SAMPLE_RATE
    const outLength = Math.max(1, Math.floor(frame.length / ratio))
    const out = new Int16Array(outLength)
    for (let i = 0; i < outLength; i += 1) {
      const start = Math.floor(i * ratio)
      const end = Math.min(frame.length, Math.floor((i + 1) * ratio))
      let sum = 0
      const count = Math.max(1, end - start)
      for (let j = start; j < end; j += 1) sum += frame[j]
      const value = Math.max(-1, Math.min(1, sum / count))
      out[i] = value < 0 ? Math.round(value * 0x8000) : Math.round(value * 0x7fff)
    }
    return out
  }

  const concatPcm = (chunks, totalSamples) => {
    const merged = new Int16Array(totalSamples)
    let offset = 0
    chunks.forEach((chunk) => {
      merged.set(chunk, offset)
      offset += chunk.length
    })
    return merged
  }

  const encodeWav = (pcm) => {
    const buffer = new ArrayBuffer(44 + pcm.length * 2)
    const view = new DataView(buffer)
    const writeString = (offset, text) => {
      for (let i = 0; i < text.length; i += 1) view.setUint8(offset + i, text.charCodeAt(i))
    }
    writeString(0, 'RIFF')
    view.setUint32(4, 36 + pcm.length * 2, true)
    writeString(8, 'WAVE')
    writeString(12, 'fmt ')
    view.setUint32(16, 16, true)
    view.setUint16(20, 1, true)
    view.setUint16(22, 1, true)
    view.setUint32(24, TARGET_SAMPLE_RATE, true)
    view.setUint32(28, TARGET_SAMPLE_RATE * 2, true)
    view.setUint16(32, 2, true)
    view.setUint16(34, 16, true)
    writeString(36, 'data')
    view.setUint32(40, pcm.length * 2, true)
    for (let i = 0; i < pcm.length; i += 1) {
      view.setInt16(44 + i * 2, pcm[i], true)
    }
    return new Blob([buffer], { type: 'audio/wav' })
  }

  const finishSpeech = () => {
    const totalSamples = speechSamples
    if (state.value !== 'speech') return
    state.value = 'listening'
    const chunks = parts
    resetSpeech()
    cooldownUntil = Date.now() + 300
    const durationMs = Math.round(totalSamples / (TARGET_SAMPLE_RATE / 1000))
    if (durationMs < MIN_SPEECH_MS || !chunks.length) return
    const pcm = concatPcm(chunks, totalSamples)
    try {
      onUtterance && onUtterance({ blob: encodeWav(pcm), durationMs })
    } catch (e) {
      onError && onError(e)
    }
  }

  const handleFrame = (frame, inputRate) => {
    if (!recording.value) return
    const rms = computeRms(frame)
    level.value = Math.min(1, rms * 8)
    onLevel && onLevel(level.value)
    const pcm = downsampleToPcm16(frame, inputRate)

    if (calibratedFrames < CALIBRATION_FRAMES) {
      noiseFloor += rms
      calibratedFrames += 1
      if (calibratedFrames === CALIBRATION_FRAMES) {
        noiseFloor /= CALIBRATION_FRAMES
      }
      return
    }

    const threshold = Math.max(noiseFloor * 3, 0.01) * thresholdBoost
    const voiced = rms > threshold

    if (state.value !== 'speech') {
      preRoll.push(pcm)
      if (preRoll.length > PRE_ROLL_FRAMES) preRoll.shift()
      if (voiced) {
        consecutiveVoice += 1
        if (consecutiveVoice >= 3 && Date.now() >= cooldownUntil) {
          parts = preRoll.slice()
          speechSamples = parts.reduce((sum, item) => sum + item.length, 0)
          preRoll = []
          state.value = 'speech'
          silenceFrames = 0
          onSpeechStart && onSpeechStart()
        }
      } else {
        consecutiveVoice = 0
      }
      return
    }

    parts.push(pcm)
    speechSamples += pcm.length
    if (voiced) {
      silenceFrames = 0
    } else {
      silenceFrames += 1
    }
    if (silenceFrames >= SILENCE_FRAMES || speechSamples / (TARGET_SAMPLE_RATE / 1000) >= MAX_SPEECH_FRAMES * FRAME_MS) {
      finishSpeech()
    }
  }

  const cleanup = () => {
    if (workletNode) {
      workletNode.port.onmessage = null
      try {
        workletNode.disconnect()
      } catch (e) {
        /* ignore */
      }
      workletNode = null
    }
    if (sourceNode) {
      try {
        sourceNode.disconnect()
      } catch (e) {
        /* ignore */
      }
      sourceNode = null
    }
    if (silentGain) {
      try {
        silentGain.disconnect()
      } catch (e) {
        /* ignore */
      }
      silentGain = null
    }
    if (mediaStream) {
      mediaStream.getTracks().forEach((track) => track.stop())
      mediaStream = null
    }
    if (audioContext) {
      try {
        audioContext.close()
      } catch (e) {
        /* ignore */
      }
      audioContext = null
    }
    if (workletUrl) {
      URL.revokeObjectURL(workletUrl)
      workletUrl = ''
    }
    calibratedFrames = 0
    noiseFloor = 0
    resetSpeech()
    level.value = 0
    state.value = 'idle'
  }

  const start = async () => {
    if (recording.value) return
    if (!supported.value) {
      throw new Error('当前浏览器不支持实时录音，请使用 Chrome/Edge 最新版')
    }
    try {
      mediaStream = await navigator.mediaDevices.getUserMedia({
        audio: {
          channelCount: 1,
          echoCancellation: true,
          noiseSuppression: true,
          autoGainControl: true
        }
      })
      const AudioCtx = window.AudioContext || window.webkitAudioContext
      audioContext = new AudioCtx()
      if (audioContext.state === 'suspended') {
        await audioContext.resume()
      }
      workletUrl = URL.createObjectURL(new Blob([WORKLET_SOURCE], { type: 'application/javascript' }))
      await audioContext.audioWorklet.addModule(workletUrl)
      sourceNode = audioContext.createMediaStreamSource(mediaStream)
      workletNode = new AudioWorkletNode(audioContext, 'voice-capture')
      silentGain = audioContext.createGain()
      silentGain.gain.value = 0
      sourceNode.connect(workletNode)
      workletNode.connect(silentGain)
      silentGain.connect(audioContext.destination)
      const inputRate = audioContext.sampleRate
      workletNode.port.onmessage = (event) => handleFrame(event.data, inputRate)
      recording.value = true
      state.value = 'listening'
      calibratedFrames = 0
      noiseFloor = 0
      resetSpeech()
    } catch (e) {
      cleanup()
      recording.value = false
      throw e
    }
  }

  const stop = ({ flush = true } = {}) => {
    if (!recording.value) return
    if (flush && state.value === 'speech') {
      finishSpeech()
    }
    recording.value = false
    cleanup()
  }

  const setThresholdBoost = (factor) => {
    thresholdBoost = Math.max(1, Math.min(4, Number(factor) || 1))
  }

  onBeforeUnmount(() => {
    stop({ flush: false })
  })

  return { supported, recording, state, level, start, stop, setThresholdBoost }
}
