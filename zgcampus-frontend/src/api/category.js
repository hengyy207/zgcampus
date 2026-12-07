import request from './request'

// 分类相关接口

/** 查询所有分类 */
export function listCategories() {
  return request.get('/category/list')
}
