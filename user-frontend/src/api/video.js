import request from '../utils/request'

/**
 * 视频提示词优化
 * 基于 dream-video-prompt-generator 公式：主体+运动+场景+镜头语言+光影+氛围
 * 返回中英文双版提示词
 */
export function optimizeVideoPrompt(data) {
  return request.post('/video/optimize-prompt', data, { timeout: 120000 })
}

/**
 * 电商视频脚本生成
 * 基于 ecommerce-video-marketing 6阶段流程与黄金叙事结构
 * 痛点切入 → 产品展示 → 痛点解决
 */
export function generateEcommerceScript(data) {
  return request.post('/video/ecommerce/script', data, { timeout: 180000 })
}

/**
 * 爆款视频拆解与创作
 * 基于 viral-video-copywriting 五步法
 * 拆解对标视频爆款方法论 + 创作2-3版原创文案
 */
export function analyzeViralVideo(data) {
  return request.post('/video/viral-analyze', data, { timeout: 180000 })
}

/**
 * 广告素材生成 Agent（异步提交）
 * 提交产品 brief 后立即返回 taskId，Agent 在后台编排：需求理解 → 创意策略 → 广告文案 → 脚本分镜 → 投放建议
 */
export function runAdAgent(data) {
  return request.post('/video/ad-agent', data, { timeout: 30000 })
}

/**
 * 轮询广告 Agent 任务结果（复用任务详情接口）
 * 返回任务状态 status(RUNNING/SUCCESS/FAILED) 及结果列表
 */
export function getAdAgentTask(taskId) {
  return request.get(`/user/tasks/${taskId}`)
}

/**
 * 视频Agent - 分析主题生成分镜脚本
 * 根据主题和视频模型时长限制，生成结构化分镜脚本
 */
export function analyzeVideoTopic(data) {
  return request.post('/video/agent/analyze', data, { timeout: 180000 })
}

/**
 * 视频Agent - 生成分镜预览图
 * 为指定分镜生成AI预览图片
 */
export function generateShotImage(data) {
  return request.post('/video/agent/generate-image', data, { timeout: 120000 })
}

/**
 * 视频Agent - 生成单镜头视频
 * 根据分镜信息生成单个视频片段，失败自动重试最多3次
 */
export function generateShotVideo(data) {
  return request.post('/video/agent/generate', data, { timeout: 300000 })
}

/**
 * 视频Agent - 查询视频任务状态
 * 查询视频生成任务的当前状态
 */
export function queryVideoStatus(taskId) {
  return request.get('/video/agent/query-status', { params: { taskId } })
}

/* ==================== AI短视频工作室（项目化四步） ==================== */

/** 上传商品图（dataURL，返回 /files 地址） */
export function uploadProductImage(dataUrl) {
  return request.post('/video/studio/product-images', { dataUrl }, { timeout: 60000 })
}

/** 创建短视频项目 */
export function createVideoProject(data) {
  return request.post('/video/studio/projects', data)
}

/** 我的短视频项目列表 */
export function listVideoProjects() {
  return request.get('/video/studio/projects')
}

/** 项目详情（含分镜/合成任务/积分） */
export function getVideoProject(id) {
  return request.get(`/video/studio/projects/${id}`)
}

/** 更新项目基础配置 */
export function updateVideoProject(id, data) {
  return request.put(`/video/studio/projects/${id}`, data)
}

/** 提交分镜脚本生成任务（后台生成，轮询项目状态获取进度） */
export function generateProjectScript(id, data) {
  return request.post(`/video/studio/projects/${id}/script`, data, { timeout: 30000 })
}

/** 保存编辑后的分镜 */
export function saveProjectShots(id, shots) {
  return request.put(`/video/studio/projects/${id}/shots`, { shots })
}

/** 生成单镜关键帧 */
export function generateProjectShotImage(id, shotId, data) {
  return request.post(`/video/studio/projects/${id}/shots/${shotId}/image`, data, { timeout: 180000 })
}

/** 提交单镜视频 */
export function generateProjectShotVideo(id, shotId, data) {
  return request.post(`/video/studio/projects/${id}/shots/${shotId}/video`, data, { timeout: 300000 })
}

/** 重试单镜视频 */
export function retryProjectShotVideo(id, shotId, data = {}) {
  return request.post(`/video/studio/projects/${id}/shots/${shotId}/retry`, data, { timeout: 300000 })
}

/** 轮询项目状态 */
export function getVideoProjectStatus(id) {
  return request.get(`/video/studio/projects/${id}/status`)
}

/** 合成成片 */
export function composeVideoProject(id, data) {
  return request.post(`/video/studio/projects/${id}/compose`, data)
}

/** 成片分享信息 */
export function getVideoProjectShare(id) {
  return request.get(`/video/studio/projects/${id}/share`)
}

/** 删除项目 */
export function deleteVideoProject(id) {
  return request.delete(`/video/studio/projects/${id}`)
}
