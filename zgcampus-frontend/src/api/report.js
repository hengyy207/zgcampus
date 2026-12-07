import request from './request'

// 举报相关接口（需要登录）

/**
 * 举报帖子
 * @param {{ postId: number, reason: string, detail?: string }} data
 * reason 取值：SPAM 垃圾广告 / ABUSE 辱骂攻击 / PORN 色情低俗 / ILLEGAL 违法违规 / OTHER 其他
 */
export function createReport(data) {
  return request.post('/report', data)
}
