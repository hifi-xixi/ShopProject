<template>
  <div class="reg-wrap">
    <div class="reg-card">
      <h2>注册电商平台</h2>

      <!-- 基本信息 -->
      <div class="form-row">
        <label>用户名</label>
        <input class="input" v-model.trim="form.uname" placeholder="请设置用户名" />
      </div>
      <div class="form-row">
        <label>密码</label>
        <input class="input" v-model="form.upass" type="password" placeholder="至少6位" />
      </div>
      <div class="form-row">
        <label>手机号</label>
        <input class="input" v-model.trim="form.phone" placeholder="11位手机号" />
      </div>
      <div class="form-row">
        <label>性别</label>
        <select class="input" v-model="form.sex">
          <option value="男">男</option>
          <option value="女">女</option>
        </select>
      </div>

      <!-- 邮箱验证：图形验证码 → 邮箱验证码 -->
      <div class="form-row">
        <label>邮箱</label>
        <input class="input" v-model.trim="form.email" placeholder="请输入邮箱" />
      </div>

      <!-- 图形验证码：与邮箱无关，一进页面就显示，点击图片可换一张 -->
      <div v-if="captchaUrl" class="form-row">
        <label>图形验证码（点击图片可更换）</label>
        <div class="inline-row">
          <img :src="captchaUrl" class="captcha-img" title="点击刷新" @click="refreshCaptcha" />
          <input class="input" v-model.trim="captchaCode" placeholder="输入图片中的字符" @keyup.enter="sendMail" />
          <button class="btn ghost" type="button" @click="sendMail">发送邮箱验证码</button>
        </div>
      </div>

      <div class="form-row">
        <label>邮箱验证码</label>
        <input class="input" v-model.trim="mailCode" placeholder="邮件里的6位验证码" />
      </div>

      <p v-if="error" class="tip-error">{{ error }}</p>
      <p v-if="success" class="tip-success">{{ success }}</p>

      <button class="btn primary submit" :disabled="loading" @click="submit">
        {{ loading ? '注册中…' : '注册' }}
      </button>

      <p class="foot">已有账号？<a @click="$router.push('/login')">去登录</a></p>
    </div>
  </div>
</template>

<script>
import http, { errMsg } from '../utils/request'
import { BASE_URL } from '../utils/config'

export default {
  name: 'Register',
  data () {
    return {
      form: { uname: '', upass: '', phone: '', email: '', sex: '男' },
      captchaKey: '',
      captchaUrl: '',
      captchaCode: '',
      mailCode: '',
      error: '',
      success: '',
      loading: false
    }
  },
  mounted () {
    // 一进页面就显示图形验证码（不依赖邮箱是否已填）
    this.refreshCaptcha()
  },
  methods: {
    // 刷新图形验证码：每次换一张图 + 换一个随机 key
    refreshCaptcha () {
      // key 与邮箱无关，后端按 captcha:{key} 存 5 分钟
      this.captchaKey = 'c' + Date.now() + '-' + Math.random().toString(16).slice(2, 8)
      // 带时间戳防止浏览器缓存同一张图
      this.captchaUrl = `${BASE_URL}/verify?key=${encodeURIComponent(this.captchaKey)}&t=${Date.now()}`
      this.captchaCode = ''
      this.error = ''
    },
    // 发送邮箱验证码（图形验证码在此时由后端校验）
    async sendMail () {
      if (!this.form.email) {
        this.error = '请先输入邮箱'
        return
      }
      if (!/^[\w.-]+@[\w-]+(\.[\w-]+)+$/.test(this.form.email)) {
        this.error = '邮箱格式不正确'
        return
      }
      if (!this.captchaCode) {
        this.error = '请先输入图形验证码'
        return
      }
      try {
        const res = await http.get('/sendMail', { params: { mail: this.form.email, key: this.captchaKey, code: this.captchaCode } })
        this.error = ''
        this.success = res.data || '验证码已发送，请查收邮件'
        // 图形码用一次就作废，成功后换一张新的，方便再次发送
        this.refreshCaptcha()
      } catch (e) {
        this.success = ''
        this.error = errMsg(e, '发送失败')
      }
    },
    // 3. 提交注册
    async submit () {
      if (!this.form.uname || !this.form.upass || !this.form.phone || !this.form.email) {
        this.error = '请填写用户名、密码、手机号和邮箱'
        return
      }
      if (this.form.upass.length < 6) {
        this.error = '密码至少6位'
        return
      }
      if (!this.mailCode) {
        this.error = '请先获取并填写邮箱验证码'
        return
      }
      this.loading = true
      this.error = ''
      this.success = ''
      try {
        // 邮箱验证码放在 query 参数（与后端约定一致）
        const res = await http.post('/register', this.form, { params: { mailCode: this.mailCode } })
        this.success = res.data || '注册成功'
        // 注册成功，2 秒后跳去登录
        setTimeout(() => this.$router.push('/login'), 1500)
      } catch (e) {
        this.error = errMsg(e, '注册失败')
      } finally {
        this.loading = false
      }
    }
  }
}
</script>

<style scoped>
.reg-wrap { display: flex; justify-content: center; padding: 30px 16px; }
.reg-card {
  width: 460px;
  background: #fff;
  border-radius: 12px;
  box-shadow: 0 6px 24px rgba(30, 111, 255, 0.1);
  padding: 32px;
}
.reg-card h2 { text-align: center; color: #1e6fff; margin-bottom: 22px; }

.inline-row { display: flex; gap: 10px; align-items: center; }
.inline-row .input { flex: 1; }
.captcha-img {
  height: 38px;
  width: 100px;
  object-fit: cover;
  border: 1px solid #d7e3f8;
  border-radius: 6px;
  cursor: pointer;
  flex-shrink: 0;
}
.submit { width: 100%; margin-top: 10px; }
.foot { margin-top: 18px; text-align: center; font-size: 13px; color: #666; }
.foot a { color: #1e6fff; cursor: pointer; }
</style>
