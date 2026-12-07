import request from './request'

// 点赞相关接口

/** 点赞 / 取消点赞（切换） */
export function toggleLike(postId) {
  return request.post(`/like/${postId}`)
}

/** 查询帖子点赞状态 */
export function getLikeStatus(postId) {
  return request.get(`/like/post/${postId}`)
}
