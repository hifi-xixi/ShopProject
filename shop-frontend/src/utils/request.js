import axios from 'axios'
import router from '../router'
import store from '../store'
import { BASE_URL, COUPON_BASE_URL, PRODUCT_BASE_URL, ORDER_BASE_URL, KILL_BASE_URL } from './config'

// 解包统一响应体 R{code,msg,data}：
//   code=200 → 把 res.data 换成业务数据（data），页面继续用 res.data.xxx
//   code!=200 → 抛错误，msg 作为提示信息
function unwrap (res) {
  const r = res && res.data
  if (r && typeof r.code === 'number') {
    if (r.code === 200) {
      res.data = r.data
      return res
    }
    const err = new Error(r.msg || '请求失败')
    err.response = { status: res.status, data: { message: r.msg } }
    return Promise.reject(err)
  }
  return res
}

// 创建一个带登录态 + 401 自动刷新的请求实例
// 不同微服务用不同 baseURL；opts.unwrapR=true 时自动解包后端的 R 响应体
function createInstance (baseURL, opts = {}) {
  const unwrapR = !!opts.unwrapR

  const http = axios.create({
    baseURL,
    withCredentials: true, // 让 HttpOnly 的 refresh cookie 自动带上
    timeout: 15000
  })

  // 请求拦截器：有 access token 就自动带上
  http.interceptors.request.use(config => {
    if (store.accessToken) {
      config.headers.Authorization = 'Bearer ' + store.accessToken
    }
    return config
  })

  // ---------- 刷新 access token（单飞：并发 401 只发一个 refresh 请求） ----------
  // refresh 接口固定在用户服务上，所以这里写死用 BASE_URL
  let refreshPromise = null
  function refresh () {
    if (!refreshPromise) {
      // 用一个独立的 axios，避免再被下面的响应拦截器递归处理
      refreshPromise = axios.post(BASE_URL + '/refresh', null, {
        withCredentials: true,
        timeout: 15000
      })
        .then(res => {
          if (res.data && res.data.accessToken) {
            store.setLogin(res.data.user, res.data.accessToken)
            return res.data
          }
          throw new Error('refresh failed')
        })
        .catch(err => {
          // refresh 也失败 = refresh token 已失效 → 清登录态并跳登录页
          store.clear()
          if (router.currentRoute.path !== '/login') {
            router.push({ path: '/login', query: { redirect: router.currentRoute.fullPath } })
          }
          throw err
        })
        .finally(() => { refreshPromise = null })
    }
    return refreshPromise
  }

  // 响应拦截器：成功 2xx 可选解包 R；401（token 过期/缺失）→ 先刷新 → 重发原请求
  http.interceptors.response.use(
    res => unwrapR ? unwrap(res) : res,
    async err => {
      const config = err.config
      const status = err.response && err.response.status

      // 不是 401 / 刷新接口自己 / 已经重试过 → 直接抛给页面
      if (!err.response || status !== 401 || config._retried || (config.url || '').includes('/refresh')) {
        return Promise.reject(err)
      }

      config._retried = true
      try {
        await refresh()
        return http(config) // 用新 token 重发原请求
      } catch (e) {
        return Promise.reject(err)
      }
    }
  )

  return http
}

// 用户服务实例（注册/登录/地址/个人中心等，沿用旧的"HTTP状态码+message"约定）
export const http = createInstance(BASE_URL)

// 优惠券服务实例（统一返回 R{code,msg,data}，这里自动解包）
export const couponHttp = createInstance(COUPON_BASE_URL, { unwrapR: true })

// 商品服务实例（商品/类目/购物车，统一返回 R，自动解包）
export const productHttp = createInstance(PRODUCT_BASE_URL, { unwrapR: true })

// 订单服务实例（提交订单/查订单状态，统一返回 R，自动解包）
export const orderHttp = createInstance(ORDER_BASE_URL, { unwrapR: true })

// 秒杀服务实例（抢购/查秒杀订单，统一返回 R，自动解包）
export const killHttp = createInstance(KILL_BASE_URL, { unwrapR: true })

// 统一提取后端返回的错误信息：兼容 {message:...} 和 R 的 {msg:...} 两种 body
export function errMsg (e, fallback = '请求失败') {
  const d = e.response && e.response.data
  if (d && (d.message || d.msg)) return d.message || d.msg
  if (typeof d === 'string') return d
  return (e && e.message) || fallback
}

export default http
