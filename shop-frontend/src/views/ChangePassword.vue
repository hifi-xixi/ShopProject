<template>
  <div class="pwd-wrap">
    <div class="pwd-card card">
      <h2>修改密码</h2>

      <!-- 验证方式切换：原密码 / 邮箱验证码（Element 下拉） -->
      <div class="form-row">
        <label>验证方式</label>
        <el-select v-model="mode" class="mode-select" placeholder="选择验证方式">
          <el-option label="使用原密码" value="old"></el-option>
          <el-option label="忘记原密码？改用邮箱验证" value="mail"></el-option>
        </el-select>
      </div>

      <!-- 方式一：原密码验证 -->
      <div v-if="mode === 'old'" class="form-row">
        <label>原密码</label>
        <input class="input" v-model="form.oldPass" type="password" placeholder="请输入原密码" />
      </div>

      <!-- 方式二：邮箱验证码验证 -->
      <template v-else>
        <div class="form-row">
          <label>邮箱（验证码发到此邮箱）</label>
          <div class="inline-row">
            <input class="input" :value="maskEmail(store.user && store.user.email)" disabled />
            <button class="btn ghost" type="button" :disabled="sending" @click="sendCode">
              {{ sending ? '发送中…' : '发送验证码' }}
            </button>
          </div>
        </div>
        <div class="form-row">
          <label>邮箱验证码</label>
          <input class="input" v-model.trim="form.mailCode" placeholder="邮件里的6位验证码" />
        </div>
      </template>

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

      <button class="btn primary" :disabled="loading" @click="submit">
        {{ loading ? '提交中…' : '确认修改' }}
      </button>
    </div>
  </div>
</template>

<script>
import http, { errMsg } from '../utils/request'
import store from '../store'
import { maskEmail } from '../utils/config'

export default {
  name: 'ChangePassword',
  data () {
    return {
      store,
      mode: 'old', // old=用原密码 / mail=用邮箱验证码
      form: { oldPass: '', mailCode: '', newPass: '', confirmPass: '' },
      error: '',
      success: '',
      loading: false,
      sending: false
    }
  },
  methods: {
    maskEmail,
    // 发"修改密码"验证码到自己的邮箱（已登录，后端直接按 userId 查邮箱发）
    async sendCode () {
      this.sending = true
      this.error = ''
      this.success = ''
      try {
        const res = await http.post('/sendChangeMail')
        this.success = res.data || '验证码已发送，请查收邮件'
      } catch (e) {
        this.error = errMsg(e, '发送失败')
      } finally {
        this.sending = false
      }
    },
    async submit () {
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
      if (this.mode === 'old') {
        if (!this.form.oldPass) {
          this.error = '请填写原密码'
          return
        }
      } else {
        if (!this.form.mailCode) {
          this.error = '请先获取并填写邮箱验证码'
          return
        }
      }
      this.loading = true
      this.error = ''
      this.success = ''
      try {
        // 原密码 / 邮箱验证码 二选一，没用的那个传 null，后端只认其中一个
        await http.post('/changePassword', {
          oldPass: this.mode === 'old' ? this.form.oldPass : null,
          mailCode: this.mode === 'mail' ? this.form.mailCode : null,
          newPass: this.form.newPass
        })
        this.success = '密码修改成功，请重新登录'
        // 密码已改：让所有 token（含 refresh cookie）失效，回登录页重新登录
        try {
          await http.post('/logout')
        } catch (e) { /* 忽略 */ }
        setTimeout(() => {
          store.clear()
          this.$router.push('/login')
        }, 1500)
      } catch (e) {
        this.error = errMsg(e, '修改失败')
      } finally {
        this.loading = false
      }
    }
  }
}
</script>

<style scoped>
.pwd-wrap { display: flex; justify-content: center; }
.pwd-card { width: 420px; }
.inline-row { display: flex; gap: 10px; align-items: center; }
.inline-row .input { flex: 1; }
.mode-select { width: 100%; }
</style>
