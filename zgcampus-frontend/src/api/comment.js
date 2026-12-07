import request from './request'

// 评论相关接口

/** 发表评论 */
export function addComment(data) {
  return request.post('/comment', data)
}

/**
 * 分页查询某帖子的评论（按时间倒序，最新评论在最前，每页默认 10 条）
 * params: { postId, page, size }
 * 返回 PageResult：{ records, total, page, size }
 */
export function pageComments(params) {
  return request.get('/comment/page', { params })
}

/** 删除评论 */
export function deleteComment(id) {
  return request.delete(`/comment/${id}`)
}

/**
 * 我的评论（分页）
 * 返回的 CommentVO 里带 postId 和 postTitle，用于跳回原帖
 * params: { page, size }
 */
export function pageMyComments(params) {
  return request.get('/comment/my', { params })
}
