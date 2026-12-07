import request from './request'

// 后台管理相关接口（需要管理员权限）

/** 分页查询用户列表 */
export function pageUsers(params) {
  return request.get('/admin/user/page', { params })
}

/** 删除用户 */
export function deleteUser(id) {
  return request.delete(`/admin/user/${id}`)
}

/** 分页查询所有帖子 */
export function pageAllPosts(params) {
  return request.get('/admin/post/page', { params })
}

/** 删除违规帖子 */
export function deletePostByAdmin(id) {
  return request.delete(`/admin/post/${id}`)
}

/** 分页查询操作日志（审计） */
export function pageLogs(params) {
  return request.get('/admin/log/page', { params })
}

/** 强制某用户下线（所有设备的 Token 一起失效），返回被踢下线的会话数 */
export function kickUser(id) {
  return request.post(`/admin/user/${id}/kick`)
}

/** 手动触发一次浏览量回填（Redis 缓冲 → MySQL），返回本次处理的帖子数 */
export function flushViewCount() {
  return request.post('/admin/view-count/flush')
}

/** 分页查询举报（内容审核队列） */
export function pageReports(params) {
  return request.get('/admin/report/page', { params })
}

/**
 * 处理举报
 * @param {number} id 举报ID
 * @param {{ result: 'CONFIRM' | 'REJECT', remark?: string }} data
 *   CONFIRM = 举报成立（帖子按违规下架）；REJECT = 举报不成立（驳回，帖子恢复）
 */
export function handleReport(id, data) {
  return request.post(`/admin/report/${id}/handle`, data)
}


