<script setup>
import { Brush, Headset, Microphone, Picture, Promotion, VideoCamera, VideoPlay } from '@element-plus/icons-vue'
import HubShell from '../../components/HubShell.vue'
import AiImage from '../ai/AiImage.vue'
import AiVideo from '../ai/AiVideo.vue'
import VideoAgent from '../ai/VideoAgent.vue'
import AdAgent from '../ai/AdAgent.vue'
import CanvasAnimation from '../canvas/CanvasAnimation.vue'
import TTS from '../voice/TTS.vue'
import ASR from '../voice/ASR.vue'

const tabs = [
  { name: 'ai-image', label: 'AI配图', icon: Picture, component: AiImage },
  { name: 'ai-video', label: 'AI视频', icon: VideoCamera, component: AiVideo },
  { name: 'video-agent', label: '短视频工作室', icon: VideoPlay, component: VideoAgent },
  { name: 'ad-agent', label: '广告Agent', icon: Promotion, component: AdAgent },
  { name: 'canvas', label: 'Canvas动画', icon: Brush, component: CanvasAnimation },
  { name: 'tts', label: '语音合成', icon: Headset, component: TTS },
  { name: 'asr', label: '语音识别', icon: Microphone, component: ASR }
]
</script>

<template>
  <HubShell
    title="视觉创作台"
    eyebrow="VISUAL STUDIO"
    description="图片、视频、动画与语音，一站式完成内容创作"
    :tabs="tabs"
  />
</template>
