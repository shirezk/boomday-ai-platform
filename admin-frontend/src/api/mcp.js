import request from '../utils/request'

export function saveMcpConfig(data) {
  return request.post('/admin/mcp/save', data)
}

export function testMcpConnection() {
  return request.post('/admin/mcp/test')
}

export function listMcpTools() {
  return request.get('/admin/mcp/tools')
}

export function callMcpTool(data) {
  return request.post('/admin/mcp/call', data)
}

export function getMcpConfig() {
  return request.get('/admin/mcp/config')
}

// 保存工具启停状态（平台级）
export function saveMcpTools(tools) {
  return request.post('/admin/mcp/tools/enabled', tools)
}
