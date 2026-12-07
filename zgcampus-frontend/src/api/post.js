import request from './request'

// 帖子相关接口

/** 发布帖子 */
export function createPost(data) {
  return request.post('/post', data)
}

/** 分页查询帖子列表，params: { page, size, categoryId, keyword } */
export function pagePosts(params) {
  return request.get('/post/page', { params })
}

/** 查看帖子详情 */
export function getPostDetail(id) {
  return request.get(`/post/${id}`)
}

/** 热榜：按热度取前 N 篇（热度 = 点赞×3 + 浏览×1） */
export function getHotPosts(limit = 10) {
  return request.get('/post/hot', { params: { limit } })
}

/** 编辑帖子（本人或管理员） */
export function updatePost(id, data) {
  return request.put(`/post/${id}`, data)
}

/**
 * 我的帖子（分页）
 * 注意：后端接口是 /post/my，必须放在 /post/{id} 之前理解——
 * 两者路径不冲突（一个是固定词 my，一个是数字 id），Spring 会精确匹配
 * params: { page, size, categoryId, keyword }
 */
export function pageMyPosts(params) {
  return request.get('/post/my', { params })
}

/** 删除帖子 */
export function deletePost(id) {
  return request.delete(`/post/${id}`)
}
