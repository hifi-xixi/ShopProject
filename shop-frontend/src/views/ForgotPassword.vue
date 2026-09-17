<template>
  <div class="fp-wrap">
    <div class="fp-card card">
      <h2>找回密码</h2>
      <p class="sub">输入注册邮箱，用邮箱验证码重置密码</p>

      <div class="form-row">
        <label>邮箱</label>
        <input class="input" v-model.trim="form.email" placeholder="注册时使用的邮箱" />
      </div>

      <div class="form-row">
        <label>邮箱验证码</label>
        <div class="inline-row">
          <input class="input" v-model.trim="form.code" placeholder="邮件里的6位验证码" />
          <button class="btn ghost" type="button" :disabled="sending" @click="sendCode">
            {{ sending ? '发送中…' : '发送验证码' }}
          </button>
        </div>
      </div>

      <div class="form-row">
        <label>新密码</label>
        <input class="input" v-model="form.newPass" type="password" placeholder="至少6位" />
      </div>
      <div class="form-row">
        <label>确认新密码</label>
        <input class="input" v-model="form.confirmPass" type="password" placeholder="再次输入新密码" @keyup.enter="submit" />
      </div>

      <p v-if="error" class="tip-error">{{ error }}</p>
      <p v-if="success" class="tip-success">{{ success }}</p>

      <button class="btn primary submit" :disabled="loading" @click="submit">
        {{ loading ? '提交中…' : '重置密码' }}
      </button>

      <p class="foot">想起密码了？<a @click="$router.push('/login')">去登录</a></p>
    </div>
  </div>
</template>

<script>
import http, { errMsg } from '../utils/request'

export default {
  name: 'ForgotPassword',
  data () {
    return {
      form: { email: '', code: '', newPass: '', confirmPass: '' },
      error: '',
      success: '',
      loading: false,
      sending: false
    }
  },
  methods: {
    // 发送重置验证码（未登录，后端防枚举：邮箱不存在也提示已发送）
    async sendCode () {
      if (!this.form.email) {
        this.error = '请先输入邮箱'
        return
      }
      if (!/^[\w.-]+@[\w-]+(\.[\w-]+)+$/.test(this.form.email)) {
        this.error = '邮箱格式不正确'
        return
      }
      this.sending = true
      this.error = ''
      this.success = ''
      try {
        const res = await http.post('/sendResetCode', null, { params: { email: this.form.email } })
        this.success = res.data || '邮件已发送，请查收'
      } catch (e) {
        this.error = errMsg(e, '发送失败')
      } finally {
        this.sending = false
      }
    },
    async submit () {
      if (!this.form.email) {
        this.error = '请先输入邮箱'
        return
      }
      if (!/^[\w.-]+@[\w-]+(\.[\w-]+)+$/.test(this.form.email)) {
        this.error = '邮箱格式不正确'
        return
      }
      if (!this.form.code) {
        this.error = '请先获取并填写邮箱验证码'
        return
      }
      if (!this.form.newPass) {
        this.error = '请填写新密码'
        return
      }
      if (this.form.newPass.length < 6) {
        this.error = '新密码至少6位'
        return
      }
      if (this.form.newPass !== this.form.confirmPass) {
        this.error = '两次输入的新密码不一致'
        return
      }
      this.loading = true
      this.error = ''
      this.success = ''
      try {
        const res = await http.post('/forgotPassword', {
          email: this.form.email,
          code: this.form.code,
          newPass: this.form.newPass
        })
        this.success = res.data || '密码重置成功，请重新登录'
        setTimeout(() => this.$router.push('/login'), 1500)
      } catch (e) {
        this.error = errMsg(e, '重置失败')
      } finally {
        this.loading = false
      }
    }
  }
}
</script>

<style scoped>
.fp-wrap { display: flex; justify-content: center; padding: 30px 16px; }
.fp-card { width: 420px; }
.fp-card h2 { text-align: center; margin-bottom: 6px; }
.sub { text-align: center; font-size: 13px; color: #999; margin-bottom: 24px; }
.inline-row { display: flex; gap: 10px; align-items: center; }
.inline-row .input { flex: 1; }
.submit { width: 100%; margin-top: 8px; }
.foot { margin-top: 18px; text-align: center; font-size: 13px; color: #666; }
.foot a { color: #1e6fff; cursor: pointer; }
</style>
