import Vue from 'vue'

// 全局唯一的登录状态
// access token 只存内存（防 XSS 偷走）；用户信息存 localStorage（避免刷新页面后顶栏闪一下）
const state = Vue.observable({
  user: JSON.parse(localStorage.getItem('ecommerce_user') || 'null'),
  accessToken: '' // 刷新页面后为空，靠 refresh cookie 调 /refresh 重新拿
})

export default {
  get user () { return state.user },
  get accessToken () { return state.accessToken },
  get isLoggedIn () { return !!(state.user && state.user.uid) },

  // 登录成功 / 刷新成功：写入登录态
  setLogin (user, accessToken) {
    state.user = user
    state.accessToken = accessToken
    localStorage.setItem('ecommerce_user', JSON.stringify(user))
  },

  // 仅更新 access token（refresh 接口换新 token 时用）
  setAccessToken (accessToken) {
    state.accessToken = accessToken
  },

  // 退出 / 会话失效：清空登录态（同时清 localStorage）
  clear () {
    state.user = null
    state.accessToken = ''
    localStorage.removeItem('ecommerce_user')
  }
}
