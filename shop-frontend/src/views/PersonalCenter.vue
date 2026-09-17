<template>
  <div>
    <div class="card">
      <h2>个人中心</h2>

      <!-- 头像 -->
      <div class="avatar-row">
        <img v-if="store.user && store.user.photo" :src="photoUrl(store.user.photo)" class="avatar" alt="头像" />
        <img v-else class="avatar" src="data:image/svg+xml;utf8,<svg xmlns='http://www.w3.org/2000/svg' width='80' height='80'><rect width='80' height='80' fill='%23d7e3f8'/><text x='50%25' y='54%25' text-anchor='middle' font-size='34'>👤</text></svg>" alt="默认头像" />
        <button class="btn ghost" @click="pickFile">更换头像</button>
        <button v-if="store.user && store.user.photo" class="btn ghost" @click="resetAvatar">换回默认头像</button>
        <input ref="file" type="file" accept="image/*" style="display:none" @change="onFileChange" />
      </div>

      <!-- 只读信息 -->
      <div class="info-grid" v-if="store.user">
        <div class="info-item">
          <label>用户名</label>
          <span>{{ store.user.uname }}</span>
        </div>
        <div class="info-item">
          <label>邮箱</label>
          <span>{{ maskEmail(store.user.email) }}</span>
        </div>
        <div class="info-item">
          <label>手机号</label>
          <span>{{ store.user.phone }}</span>
        </div>
        <div class="info-item">
          <label>注册时间</label>
          <span>{{ formatTime(store.user.createTime) }}</span>
        </div>
      </div>

      <!-- 可编辑信息 -->
      <div class="edit-box">
        <div class="edit-row">
          <label>性别</label>
          <select class="input" v-model="form.sex">
            <option value="男">男</option>
            <option value="女">女</option>
          </select>
        </div>
        <div class="edit-row">
          <label>手机号</label>
          <input class="input" v-model.trim="form.phone" placeholder="11位手机号" />
        </div>
      </div>

      <p v-if="error" class="tip-error">{{ error }}</p>
      <p v-if="success" class="tip-success">{{ success }}</p>

      <button class="btn primary" :disabled="saving" @click="saveInfo">
        {{ saving ? '保存中…' : '保存修改' }}
      </button>
    </div>
  </div>
</template>

<script>
import http, { errMsg } from '../utils/request'
import store from '../store'
import { photoUrl, formatTime, maskEmail } from '../utils/config'
import { uploadFile } from '../utils/upload'

export default {
  name: 'PersonalCenter',
  data () {
    return {
      store,
      form: { sex: '男', phone: '' },
      error: '',
      success: '',
      saving: false
    }
  },
  created () {
    if (store.user) {
      this.form.sex = store.user.sex || '男'
      this.form.phone = store.user.phone || ''
    }
  },
  methods: {
    photoUrl,
    formatTime,
    maskEmail,
    pickFile () {
      this.$refs.file.click()
    },
    async onFileChange (e) {
      const file = e.target.files[0]
      if (!file) return
      try {
        const key = await uploadFile(file, 'avatar')
        // 头像单独保存，顺便刷新本地登录态里的 photo
        const res = await http.put('/updateInfo', { photo: key })
        if (res.data && res.data.user) {
          store.setLogin(res.data.user, store.accessToken)
          this.success = '头像已更新'
        }
        this.error = ''
      } catch (err) {
        this.error = errMsg(err, '头像更新失败')
      }
      e.target.value = ''
    },
    // 换回默认头像：传空字符串让后端清空 photo
    async resetAvatar () {
      this.saving = true
      this.error = ''
      this.success = ''
      try {
        const res = await http.put('/updateInfo', { photo: '' })
        if (res.data && res.data.user) {
          store.setLogin(res.data.user, store.accessToken)
          this.success = '已换回默认头像'
        }
      } catch (e) {
        this.error = errMsg(e, '操作失败')
      } finally {
        this.saving = false
      }
    },
    async saveInfo () {
      this.saving = true
      this.error = ''
      this.success = ''
      try {
        const res = await http.put('/updateInfo', { phone: this.form.phone, sex: this.form.sex })
        if (res.data && res.data.user) {
          store.setLogin(res.data.user, store.accessToken)
          this.success = '保存成功'
        }
      } catch (e) {
        this.error = errMsg(e, '保存失败')
      } finally {
        this.saving = false
      }
    }
  }
}
</script>

<style scoped>
.avatar-row {
  display: flex;
  align-items: center;
  gap: 16px;
  margin-bottom: 20px;
}
.avatar {
  width: 80px;
  height: 80px;
  border-radius: 50%;
  object-fit: cover;
  border: 2px solid #1e6fff;
}

.info-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 14px;
  margin-bottom: 22px;
  background: #f7faff;
  border-radius: 8px;
  padding: 16px;
}
.info-item label { display: block; font-size: 12px; color: #999; margin-bottom: 4px; }
.info-item span { font-size: 15px; color: #333; }

.edit-box {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
  margin-bottom: 18px;
}
.edit-row label { display: block; font-size: 13px; color: #666; margin-bottom: 6px; }
</style>
