import { computed, onBeforeUnmount, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { retrySubTask } from '../api/ecommerce'
import { downloadUrl, downloadZip } from '../utils/download'

const POLL_INTERVAL = 3000
// 电商图片生成耗时较长，轮询上限约 15 分钟
const POLL_MAX_TIMES = 300

// 解析子任务元数据(后端 buildSubTaskMetaJson 写入 userPrompt)
export function parseSubTaskMeta(sub) {
  const raw = sub?.userPrompt
  if (typeof raw !== 'string' || !raw.startsWith('{')) return {}
  try {
    return JSON.parse(raw)
  } catch (e) {
    return {}
  }
}

// 解析子任务结果中的首张图片
export function parseSubTaskImage(sub) {
  const results = Array.isArray(sub?.results) ? sub.results : []
  const imageResult = results.find((r) => r.resultType === 'image' || r.resultType === 'IMAGE')
  let urls = imageResult?.imageUrls
  if (typeof urls === 'string') {
    try {
      urls = JSON.parse(urls)
    } catch (e) {
      urls = []
    }
  }
  return Array.isArray(urls) && urls.length ? urls[0] : ''
}

// 默认子任务映射: 读取 meta 中的标题/模块/风格/序号
export function mapEcommerceSubTasks(detail) {
  const list = detail?.subTasks || detail?.subTasksList || []
  return list.map((s, i) => {
    const meta = parseSubTaskMeta(s)
    return {
      subTaskId: s.id || s.subTaskId || s.taskId,
      slotKey: meta.type || s.taskType || `slot_${i}`,
      title: meta.title || `图片${i + 1}`,
      moduleType: meta.moduleType || '',
      moduleName: meta.moduleName || '',
      styleName: meta.styleName || '',
      viewName: meta.viewName || '',
      sourceIndex: typeof meta.sourceIndex === 'number' ? meta.sourceIndex : i,
      status: (s.status || 'PENDING').toUpperCase(),
      imageUrl: parseSubTaskImage(s),
      errorMsg: s.errorMsg || ''
    }
  })
}

export const statusText = (s) =>
  ({ PENDING: '排队中', RUNNING: '生成中', SUCCESS: '已完成', FAILED: '生成失败' })[s] || s

export const statusType = (s) =>
  ({ PENDING: 'info', RUNNING: 'warning', SUCCESS: 'success', FAILED: 'danger' })[s] || 'info'

// 结果区统计：完成数/失败数/是否生成中
export function useResultStats(subTasks, submitting) {
  const doneCount = computed(
    () => subTasks.value.filter((s) => s.status === 'SUCCESS' || s.status === 'FAILED').length
  )
  const failedCount = computed(() => subTasks.value.filter((s) => s.status === 'FAILED').length)
  const isGenerating = computed(
    () =>
      submitting.value ||
      (subTasks.value.length > 0 && doneCount.value < subTasks.value.length)
  )
  return { doneCount, failedCount, isGenerating }
}

// 将页面滚动回左侧表单
export function scrollToForm() {
  const el = document.querySelector('.form-card')
  if (el) {
    el.scrollIntoView({ behavior: 'smooth', block: 'start' })
  }
}

/**
 * 电商任务通用轮询/重试/下载逻辑
 * @param {Function} fetchDetail 任务详情接口
 * @param {Function} mapDetail 自定义子任务映射(可选)
 * @param {Function} onFinished 全部完成回调(可选)
 */
export function useEcommerceTask({ fetchDetail, mapDetail, onFinished } = {}) {
  const taskId = ref(null)
  const subTasks = ref([])
  const submitting = ref(false)
  const retrying = ref(new Set())
  let timer = null
  let pollCount = 0

  const stopPolling = () => {
    if (timer) {
      clearTimeout(timer)
      timer = null
    }
  }

  const isAllDone = (list) => {
    if (!list || list.length === 0) return false
    return list.every((s) => s.status === 'SUCCESS' || s.status === 'FAILED')
  }

  const startPolling = () => {
    stopPolling()
    pollCount = 0
    const tick = async () => {
      if (!taskId.value) return
      pollCount += 1
      try {
        const detail = await fetchDetail(taskId.value)
        const mapped = (mapDetail || mapEcommerceSubTasks)(detail)
        subTasks.value = mapped
        if (isAllDone(mapped)) {
          stopPolling()
          ElMessage.success('生成任务已完成')
          if (onFinished) onFinished(mapped)
          return
        }
      } catch (e) {
        // 静默错误，继续轮询
      }
      if (pollCount >= POLL_MAX_TIMES) {
        stopPolling()
        // 超时后不把任务判为失败：后端可能仍在生成，仅停止前端轮询并提示去任务历史查看
        ElMessage.warning('生成时间较长，后台可能仍在继续，可稍后到任务历史查看')
        if (onFinished) onFinished(subTasks.value)
        return
      }
      timer = setTimeout(tick, POLL_INTERVAL)
    }
    timer = setTimeout(tick, POLL_INTERVAL)
  }

  const begin = (id, placeholders = []) => {
    taskId.value = id
    subTasks.value = placeholders
    startPolling()
  }

  const handleRetry = async (sub) => {
    if (!sub?.subTaskId) {
      ElMessage.warning('子任务ID不存在，请稍后再试')
      return
    }
    if (retrying.value.has(sub.subTaskId)) return
    retrying.value.add(sub.subTaskId)
    try {
      await retrySubTask(sub.subTaskId)
      sub.status = 'RUNNING'
      sub.errorMsg = ''
      ElMessage.success('已重新提交，正在生成...')
      if (!timer && taskId.value) startPolling()
    } catch (e) {
      // request.js 已统一提示，避免重复弹错
      if (!e || !e.__notified) {
        ElMessage.error(e?.message || '重试失败')
      }
    } finally {
      retrying.value.delete(sub.subTaskId)
    }
  }

  const handleDownload = async (sub, filename) => {
    if (!sub?.imageUrl) return
    await downloadUrl(sub.imageUrl, filename || `${sub.title || 'image'}.jpg`)
  }

  // 批量下载：服务端打包 ZIP，避免浏览器拦截连续多次下载
  const downloadAll = async (filename = '电商图片.zip') => {
    const urls = subTasks.value.filter((s) => s.imageUrl).map((s) => s.imageUrl)
    if (!urls.length) {
      ElMessage.warning('暂无可下载的图片')
      return
    }
    try {
      await downloadZip(urls, filename)
      ElMessage.success('已开始打包下载')
    } catch (e) {
      // request.js 已统一提示，避免重复弹错
      if (!e || !e.__notified) {
        ElMessage.error(e?.message || '批量下载失败，请稍后重试')
      }
    }
  }

  const retryAllFailed = async () => {
    const failedList = subTasks.value.filter((s) => s.status === 'FAILED' && s.subTaskId)
    for (const sub of failedList) {
      await handleRetry(sub)
    }
  }

  onBeforeUnmount(stopPolling)

  return {
    taskId,
    subTasks,
    submitting,
    retrying,
    begin,
    stopPolling,
    handleRetry,
    retryAllFailed,
    handleDownload,
    downloadAll,
    statusText,
    statusType
  }
}

// 校验图片文件类型与大小
export function validateImageFile(file, maxMB = 10) {
  if (!file) return '图片读取失败'
  if (!/^image\/(jpeg|jpg|png|webp)$/.test(file.type || '')) {
    return '仅支持 jpg/png/webp 格式图片'
  }
  if (file.size > maxMB * 1024 * 1024) {
    return `图片大小不能超过 ${maxMB}MB`
  }
  return ''
}

// 读取并压缩图片为 base64(最长边 maxEdge, JPEG)
export function readCompressedImage(file, maxEdge = 2048, quality = 0.85) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onerror = () => reject(new Error('图片读取失败'))
    reader.onload = () => {
      const img = new Image()
      img.onerror = () => reject(new Error('图片解析失败'))
      img.onload = () => {
        const scale = Math.min(1, maxEdge / Math.max(img.width, img.height))
        const canvas = document.createElement('canvas')
        canvas.width = Math.max(1, Math.round(img.width * scale))
        canvas.height = Math.max(1, Math.round(img.height * scale))
        const ctx = canvas.getContext('2d')
        ctx.fillStyle = '#ffffff'
        ctx.fillRect(0, 0, canvas.width, canvas.height)
        ctx.drawImage(img, 0, 0, canvas.width, canvas.height)
        resolve(canvas.toDataURL('image/jpeg', quality))
      }
      img.src = reader.result
    }
    reader.readAsDataURL(file)
  })
}
