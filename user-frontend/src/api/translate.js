import request from '../utils/request'

/** 获取支持语言列表 */
export function getLanguages() {
  return request.get('/translate/languages')
}

/** 文本翻译 */
export function translateText(data) {
  return request.post('/translate/text', data, { timeout: 180000 })
}

/** 术语库匹配 */
export function matchGlossary(data) {
  return request.post('/translate/glossary', data, { timeout: 180000 })
}

/** 文档翻译 */
export function translateDocument(formData, onProgress) {
  return request.post('/translate/document', formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 300000,
    onUploadProgress: onProgress
  })
}
