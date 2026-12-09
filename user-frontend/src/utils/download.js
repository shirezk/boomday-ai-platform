import request from './request'

/**
 * 统一文件下载工具：优先走 Blob 落盘，跨域受限时回退新窗口打开。
 */

export function safeFileName(name, fallback = 'download') {
  const text = String(name || fallback)
    .replace(/[\\/:*?"<>|]/g, '_')
    .replace(/\s+/g, ' ')
    .trim()
  return text || fallback
}

export function downloadBlob(blob, filename = 'download') {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = safeFileName(filename)
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  // 延迟释放，避免部分浏览器在下载启动前失效
  setTimeout(() => URL.revokeObjectURL(url), 10000)
}

function inferNameFromUrl(url, fallback = 'file') {
  try {
    const path = new URL(url).pathname
    const name = decodeURIComponent(path.split('/').pop() || '')
    return name || fallback
  } catch (e) {
    return fallback
  }
}

/**
 * 下载远程文件。优先 fetch 转 Blob，失败时打开新窗口由浏览器处理。
 */
export async function downloadUrl(url, filename) {
  if (!url) return false
  const name = filename || inferNameFromUrl(url)
  try {
    const res = await fetch(url, { mode: 'cors', credentials: 'omit' })
    if (!res.ok) throw new Error('download failed')
    const blob = await res.blob()
    downloadBlob(blob, name)
    return true
  } catch (e) {
    window.open(url, '_blank', 'noopener')
    return false
  }
}

/**
 * 服务端打包下载多个文件，避免浏览器拦截连续多次下载。
 */
export async function downloadZip(urls, filename = 'images.zip') {
  const list = (urls || []).filter((u) => typeof u === 'string' && u.trim())
  if (!list.length) {
    throw new Error('没有可下载的文件')
  }
  const blob = await request({
    url: '/media/download-zip',
    method: 'post',
    data: { urls: list, filename },
    responseType: 'blob',
    timeout: 120000
  })
  downloadBlob(blob, filename)
  return true
}
