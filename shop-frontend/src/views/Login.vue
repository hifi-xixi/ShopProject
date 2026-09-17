<template>
  <div class="auth-wrap">
    <div class="auth-card">
      <h2>欢迎登录</h2>
      <p class="sub">登录后 7 天内免密访问</p>

      <div class="form-row">
        <input
          class="input"
          v-model.trim="form.uname"
          placeholder="用户名"
          @keyup.enter="submit"
        />
      </div>
      <div class="form-row">
        <input
          class="input"
          v-model="form.upass"
          type="password"
          placeholder="密码"
          @keyup.enter="submit"
        />
      </div>

      <p v-if="error" class="tip-error">{{ error }}</p>
      <p v-if="success" class="tip-success">{{ success }}</p>

      <button class="btn primary submit" :disabled="loading" @click="submit">
        {{ loading ? '登录中…' : '登录' }}
      </button>

      <p class="foot">
        还没有账号？<a @click="$router.push('/register')">去注册</a>
        <span class="sep">|</span>
        <a @click="$router.push('/forgot')">忘记密码？</a>
      </p>
    </div>
  </div>
</template>

<script>
import http, { errMsg } from '../utils/request'
import store from '../store'

export default {
  name: 'Login',
  data () {
    return {
      form: { uname: '', upass: '' },
      error: '',
      success: '',
      loading: false
    }
  },
  methods: {
    async submit () {
      if (!this.form.uname || !this.form.upass) {
        this.error = '请输入用户名和密码'
        return
      }
      this.loading = true
      this.error = ''
      this.success = ''
      try {
        const res = await http.post('/login', { uname: this.form.uname, upass: this.form.upass })
        if (res.data && res.data.accessToken) {
          store.setLogin(res.data.user, res.data.accessToken)
          this.success = '登录成功，正在跳转…'
          // 登录成功后回到来源页面，否则回首页
          this.$router.push(this.$route.query.redirect || '/')
        } else {
          this.error = '用户名或密码错误'
        }
      } catch (e) {
        this.error = errMsg(e, '登录失败')
      } finally {
        this.loading = false
      }
    }
  }
}
</script>

<style scoped>
.auth-wrap {
  display: flex;
  justify-content: center;
  padding: 40px 16px;
}
.auth-card {
  width: 380px;
  background: #fff;
  border-radius: 12px;
  box-shadow: 0 6px 24px rgba(30, 111, 255, 0.1);
  padding: 36px 32px;
}
.auth-card h2 { text-align: center; color: #1e6fff; margin-bottom: 6px; }
.sub { text-align: center; font-size: 13px; color: #999; margin-bottom: 24px; }
.submit { width: 100%; margin-top: 8px; }
.foot { margin-top: 18px; text-align: center; font-size: 13px; color: #666; }
.foot a { color: #1e6fff; cursor: pointer; }
.foot .sep { margin: 0 8px; color: #ddd; }
</style>
