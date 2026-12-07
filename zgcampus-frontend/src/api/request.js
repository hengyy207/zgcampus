import axios from 'axios'
import { ElMessage } from 'element-plus'

// 创建 Axios 实例，统一配置
const request = axios.create({
  baseURL: '',          // 开发环境走 vite 代理
  timeout: 10000        // 10 秒超时
})

// 请求拦截器：自动带上登录 Token
request.interceptors.request.use(config => {
  const token = localStorage.getItem('token')
  if (token) {
    // 后端约定：Authorization: Bearer token
    config.headers['Authorization'] = `Bearer ${token}`
  }
  return config
})

// 响应拦截器：统一处理错误、解包 Result
request.interceptors.response.use(
  response => {
    // Token 自动续期：后端发现 Token 快过期了，会在响应头里塞一个新的
    // （跨域下要后端配置 Access-Control-Expose-Headers 才读得到，见 SecurityConfig）
    const refreshed = response.headers['x-refresh-token']
    if (refreshed) {
      // 只更新 localStorage 就够了：请求拦截器每次都是从 localStorage 取 Token 的，
      // 这样也避免了在拦截器里 import store 造成的循环依赖
      localStorage.setItem('token', refreshed)
    }

    const res = response.data
    // 后端统一返回 { code, message, data }
    if (res.code !== 200) {
      ElMessage.error(res.message || '请求失败')
      // 401：登录过期，跳转登录页
      if (res.code === 401) {
        localStorage.removeItem('token')
        localStorage.removeItem('userInfo')
        window.location.href = '/login'
      }
      return Promise.reject(new Error(res.message))
    }
    return res.data
  },
  error => {
    ElMessage.error(error.message || '网络异常')
    return Promise.reject(error)
  }
)

export default request
