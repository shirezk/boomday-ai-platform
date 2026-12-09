import request from '../utils/request'

// B4 工作空间媒体存储配额（仅展示与告警，不拦截上传）
export function getMediaQuota(workspaceId) {
  return request.get('/user/media/quota', { params: { workspaceId } })
}

// 上传图片到媒体库，返回可访问 URL
export function uploadMedia(file) {
  const formData = new FormData()
  formData.append('file', file)
  return request({
    url: '/user/media/upload',
    method: 'post',
    data: formData,
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}
