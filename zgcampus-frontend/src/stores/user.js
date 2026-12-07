import { defineStore } from 'pinia'
import { login as loginApi, getUserInfo, logout as logoutApi } from '../api/user'

// 用户状态管理（Pinia）
export const useUserStore = defineStore('user', {
  state: () => ({
    // 从 localStorage 恢复登录状态
    token: localStorage.getItem('token') || '',
    userInfo: JSON.parse(localStorage.getItem('userInfo') || 'null')
  }),

  getters: {
    // 是否已登录
    isLoggedIn: (state) => !!state.token,
    // 是否管理员
    isAdmin: (state) => state.userInfo?.role === 'ADMIN'
  },

  actions: {
    // 登录：保存 token 和用户信息
    async login(loginForm) {
      const data = await loginApi(loginForm)
      this.token = data.token
      this.userInfo = data.user
      localStorage.setItem('token', data.token)
      localStorage.setItem('userInfo', JSON.stringify(data.user))
    },

    // 退出登录：先通知后端把这个 Token 作废，再清本地状态
    async logout() {
      try {
        // 让服务端把当前 Token 从白名单里删掉（立即失效）
        await logoutApi()
      } catch (e) {
        // 网络异常或 Token 本来就已经失效：本地照样要清干净，不能因为接口报错就退不出去
      }
      this.token = ''
      this.userInfo = null
      localStorage.removeItem('token')
      localStorage.removeItem('userInfo')
    },

    // 刷新当前用户信息
    async fetchUserInfo() {
      this.userInfo = await getUserInfo()
      localStorage.setItem('userInfo', JSON.stringify(this.userInfo))
    }
  }
})
