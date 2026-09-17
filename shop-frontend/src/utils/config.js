// ===== 前端公共配置 =====
// ============================================================
// 前后端公网地址统一收口在这里：
// 以后 natapp 隧道域名/端口变了，只需要改下面两个变量，其余不用动
// ============================================================

// 后端公网地址（natapp web/HTTP 隧道，指向本机网关 80）。
// ⚠️ 必须是 web 类型隧道，TCP 隧道不转发 HTTP 请求（会报"禁止WEB访问"）。
// 例：'http://xxxx.natappfree.cc'
export const BACKEND_BASE_URL = 'http://localhost:80'

// 前端自身公网地址（natapp web/HTTP 隧道，指向本机前端 devServer 8888）。
// 主要用于后端支付宝支付完成后的回跳地址，前端自身一般用不到。
// 例：'http://yyyy.natappfree.cc'
export const FRONTEND_BASE_URL = 'http://localhost:8888'

// ---- 以下由 BACKEND_BASE_URL 派生，不用手改 ----

// 网关 /api/shop/user/** 会转发到 shop-user 的 /shop/user/**
export const BASE_URL = BACKEND_BASE_URL + '/api/shop/user'

// 优惠券微服务：网关 /api/shop/coupon/** 会转发到 shop-coupon 的 /shop/coupon/**
export const COUPON_BASE_URL = BACKEND_BASE_URL + '/api/shop/coupon'

// 商品微服务：网关把 /api/shop/product|category|car/** 都转发到 shop-product
// 一个实例共用，请求路径写成 /product/page、/category/tree、/car/list
export const PRODUCT_BASE_URL = BACKEND_BASE_URL + '/api/shop'

// 订单微服务：网关把 /api/shop/order/** 转发到 shop-order
export const ORDER_BASE_URL = BACKEND_BASE_URL + '/api/shop/order'

// 秒杀微服务：网关把 /api/shop/kill/** 转发到 shop-kill
export const KILL_BASE_URL = BACKEND_BASE_URL + '/api/shop/kill'

// 七牛云存储空间的绑定域名（七牛控制台-空间-域名里找）
// 上传到七牛后图片的访问地址 = OSS_DOMAIN + '/' + key，改成你自己的域名
export const OSS_DOMAIN = 'http://example.com'

// 由存储 key 拼出图片完整访问地址
// 逐段 encodeURIComponent：key 里万一有中文/空格也能正确访问（"/"分隔符保留）
export function photoUrl (key) {
  if (!key) return ''
  if (/^https?:\/\//.test(key)) return key
  return OSS_DOMAIN + '/' + key.split('/').map(encodeURIComponent).join('/')
}

/**
 * 商品图片统一入口：保证任何页面都有图
 *
 * 规则：
 *  1. img 是七牛 key（无协议前缀）→ 走 OSS_DOMAIN 拼 Qiniu 地址；
 *  2. img 是外链（dummyimage 等外部占位服务，外网不通就挂）或为空
 *     → 走后端 GET /product/img/{pid}，由后端按商品名生成 PNG，稳定可用。
 * 入参 p：Product / CartItemVo / ProductDetailVo.product，需含 pid（或 productId）与 img。
 */
export function productImgUrl (p) {
  if (!p) return ''
  const key = p.img || p.productImg || ''
  if (key && !/^https?:\/\//.test(key)) return photoUrl(key)
  const pid = p.pid || p.productId
  return pid ? PRODUCT_BASE_URL + '/product/img/' + pid : ''
}

// 邮箱脱敏：只显示 @ 前第一位和最后一位，中间用 * 替代
// 例：zhangsan@163.com → z******n@163.com；太短（≤2字符）原样返回
export function maskEmail (email) {
  if (!email) return email
  const at = email.indexOf('@')
  if (at <= 1) return email
  const local = email.slice(0, at)
  if (local.length <= 2) return email
  const head = local[0]
  const tail = local[local.length - 1]
  return head + '*'.repeat(local.length - 2) + tail + email.slice(at)
}

// 格式化后端返回的时间（可能是时间戳或字符串）
export function formatTime (val) {
  if (!val) return '-'
  if (/^\d+$/.test(String(val))) {
    return new Date(Number(val)).toLocaleString('zh-CN', { hour12: false })
  }
  const d = new Date(val)
  return isNaN(d.getTime()) ? String(val) : d.toLocaleString('zh-CN', { hour12: false })
}
