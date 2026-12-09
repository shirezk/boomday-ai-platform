import request from '../utils/request'

/* ========== 文档助手 ========== */

// 文档摘要
export function documentSummarize(data) {
  return request.post('/office/document/summarize', data, { timeout: 180000 })
}

// 信息提取
export function documentExtract(data) {
  return request.post('/office/document/extract', data, { timeout: 180000 })
}

// 文本改写
export function documentRewrite(data) {
  return request.post('/office/document/rewrite', data, { timeout: 180000 })
}

// 文档翻译
export function documentTranslate(data) {
  return request.post('/office/document/translate', data, { timeout: 180000 })
}

export function documentUpload(formData, onProgress) {
  return request.post('/office/document/upload', formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 120000,
    onUploadProgress: onProgress
  })
}

/* ========== 会议纪要 ========== */

// 上传音频转写
export function meetingTranscribe(formData, onProgress) {
  return request.post('/office/meeting/transcribe', formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 180000,
    onUploadProgress: onProgress
  })
}

// 生成会议纪要
export function meetingSummary(data) {
  return request.post('/office/meeting/summary', data, { timeout: 180000 })
}

// 提取待办事项
export function meetingTodos(data) {
  return request.post('/office/meeting/todos', data, { timeout: 180000 })
}

/* ========== PPT 生成 ========== */

// 生成 PPT 大纲
export function pptGenerate(data) {
  return request.post('/office/ppt/generate', data, { timeout: 180000 })
}

// 获取可用模板列表
export function pptTemplates() {
  return request.get('/office/ppt/template')
}

// PPT图表建议
export function pptChartSuggest(data) {
  return request.post('/office/ppt/chart-suggest', data, { timeout: 180000 })
}

// 生成PPT图示
export function pptDiagram(data) {
  return request.post('/office/ppt/diagram', data, { timeout: 180000 })
}

// 导出PPTX（返回二进制流）
export function pptExportPptx(data) {
  return request.post('/office/ppt/export', data, {
    responseType: 'blob',
    timeout: 180000
  })
}
