import http from './request'

// 向后端要七牛云上传凭证
export function getUploadToken () {
  return http.get('/getUploadToken').then(res => res.data)
}

/**
 * 生成安全的七牛 key（避免文件名里的中文/空格/特殊字符导致图片打不开）
 *
 * 例：avatar/1786605871919-a1b2c3.jpg
 * 后缀从文件名里提取（只保留字母数字，最多5位），拿不到就用文件的 MIME 类型后缀，兜底 jpg。
 */
function buildSafeKey (prefix, file) {
  // 从文件名提取后缀：如 xxx.JPG → jpg
  const extMatch = (file.name || '').match(/\.([a-zA-Z0-9]{1,5})$/)
  let ext = extMatch ? extMatch[1].toLowerCase() : ''
  if (!ext) {
    // 拿不到后缀时，从文件的 MIME type 里取：image/png → png
    const mimeExt = (file.type || '').split('/')[1]
    ext = mimeExt && /^[a-z0-9]{1,5}$/i.test(mimeExt) ? mimeExt.toLowerCase() : 'jpg'
  }
  // 随机串：保证同一秒内传多张也不会撞 key
  const rand = Math.random().toString(16).slice(2, 8)
  return `${prefix}/${Date.now()}-${rand}.${ext}`
}

// 上传单个文件到七牛云，返回 Promise<key>（存进 user.photo 的就是这个 key）
// 需要 public/index.html 里引入了七牛 SDK（window.qiniu）
export function uploadFile (file, prefix = 'shop') {
  if (!file) return Promise.reject(new Error('没有选择文件'))
  if (!window.qiniu) return Promise.reject(new Error('七牛云 SDK 未加载，请检查网络后刷新页面'))

  return getUploadToken().then(token => {
    // key 用「时间戳-随机串.后缀」生成，不用原始文件名：
    // 原文件名可能含中文/空格/特殊字符，拼进七牛 URL 会打不开（图片显示损坏）
    const key = buildSafeKey(prefix, file)
    return new Promise((resolve, reject) => {
      const observable = window.qiniu.upload(file, key, token, {}, {})
      observable.subscribe({
        next () {}, // 上传中，可在这里刷新进度条
        complete (res) {
          // res.key 就是上传成功后的 key
          resolve(res.key)
        },
        error (err) { reject(err) }
      })
    })
  })
}
