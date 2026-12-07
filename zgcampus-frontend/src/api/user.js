import request from './request'

// 用户相关接口

/** 注册 */
export function register(data) {
  return request.post('/user/register', data)
}

/** 登录，返回 { token, user } */
export function login(data) {
  return request.post('/user/login', data)
}

/** 获取当前用户信息 */
export function getUserInfo() {
  return request.get('/user/info')
}

/** 修改个人信息 */
export function updateUserInfo(data) {
  return request.put('/user/info', data)
}

/**
 * 退出登录
 * 必须调后端：JWT 是无状态的，光清前端 localStorage 只是"本地看不见了"，
 * 那个 Token 在服务端仍然有效（有效期 24 小时），被复制走照样能用
 */
export function logout() {
  return request.post('/user/logout')
}
