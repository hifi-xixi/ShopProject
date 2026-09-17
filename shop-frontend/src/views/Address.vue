<template>
  <div>
    <!-- 地址列表 -->
    <div class="card">
      <div class="card-head">
        <h2>收货地址</h2>
        <button class="btn primary" @click="openAdd">＋ 新增地址</button>
      </div>

      <p v-if="loading" class="empty">加载中…</p>
      <p v-else-if="!list.length" class="empty">还没有收货地址，点击右上角「新增地址」添加</p>

      <div v-for="addr in list" :key="addr.id" class="addr-item">
        <div class="addr-main">
          <div class="addr-line1">
            <span class="name">{{ addr.receiver }}</span>
            <span class="phone">{{ addr.phone }}</span>
            <span v-if="addr.isDefault === 1" class="default-tag">默认</span>
          </div>
          <div class="addr-line2">{{ addr.province }} {{ addr.city }} {{ addr.district }} {{ addr.detail }}</div>
        </div>
        <div class="addr-ops">
          <button v-if="addr.isDefault !== 1" class="link" @click="setDefault(addr)">设为默认</button>
          <button class="link" @click="openEdit(addr)">编辑</button>
          <button class="link danger" @click="remove(addr)">删除</button>
        </div>
      </div>
    </div>

    <!-- 新增 / 编辑表单 -->
    <div v-if="form.show" class="card">
      <h2>{{ form.id ? '编辑地址' : '新增地址' }}</h2>

      <div class="form-grid">
        <div class="form-row">
          <label>收货人</label>
          <input class="input" v-model.trim="form.receiver" placeholder="收货人姓名" />
        </div>
        <div class="form-row">
          <label>联系电话</label>
          <input class="input" v-model.trim="form.phone" placeholder="11位手机号" />
        </div>
        <div class="form-row">
          <label>省份</label>
          <input class="input" v-model.trim="form.province" placeholder="如 广东省" />
        </div>
        <div class="form-row">
          <label>城市</label>
          <input class="input" v-model.trim="form.city" placeholder="如 深圳市" />
        </div>
        <div class="form-row">
          <label>区/县</label>
          <input class="input" v-model.trim="form.district" placeholder="如 南山区" />
        </div>
        <div class="form-row">
          <label>详细地址</label>
          <input class="input" v-model.trim="form.detail" placeholder="街道、门牌号等" />
        </div>
      </div>

      <div class="form-row check-row">
        <label class="check-label">
          <input type="checkbox" v-model="form.isDefault" :true-value="1" :false-value="0" />
          设为默认地址
        </label>
        <span class="hint">默认地址只能有一个，设为默认后原默认地址会自动取消</span>
      </div>

      <p v-if="error" class="tip-error">{{ error }}</p>
      <p v-if="success" class="tip-success">{{ success }}</p>

      <div class="form-actions">
        <button class="btn primary" :disabled="saving" @click="save">{{ saving ? '保存中…' : '保存' }}</button>
        <button class="btn ghost" @click="form.show = false">取消</button>
      </div>
    </div>
  </div>
</template>

<script>
import http, { errMsg } from '../utils/request'

const emptyForm = () => ({
  show: false,
  id: null,
  receiver: '',
  phone: '',
  province: '',
  city: '',
  district: '',
  detail: '',
  isDefault: 0
})

export default {
  name: 'Address',
  data () {
    return {
      list: [],
      loading: false,
      saving: false,
      error: '',
      success: '',
      form: emptyForm()
    }
  },
  created () {
    this.loadList()
  },
  methods: {
    async loadList () {
      this.loading = true
      this.error = ''
      try {
        const res = await http.get('/address/list')
        this.list = res.data || []
      } catch (e) {
        this.error = errMsg(e, '地址列表加载失败')
      } finally {
        this.loading = false
      }
    },
    openAdd () {
      this.form = emptyForm()
      this.form.show = true
      this.error = ''
      this.success = ''
    },
    openEdit (addr) {
      this.form = {
        show: true,
        id: addr.id,
        receiver: addr.receiver,
        phone: addr.phone,
        province: addr.province,
        city: addr.city,
        district: addr.district,
        detail: addr.detail,
        isDefault: addr.isDefault
      }
      this.error = ''
      this.success = ''
    },
    validate () {
      if (!this.form.receiver || !this.form.phone) return '请填写收货人和联系电话'
      if (!this.form.province || !this.form.city || !this.form.detail) return '请填写完整的省市区和详细地址'
      if (!/^1\d{10}$/.test(this.form.phone)) return '手机号格式不正确'
      return ''
    },
    async save () {
      const err = this.validate()
      if (err) {
        this.error = err
        return
      }
      this.saving = true
      this.error = ''
      this.success = ''
      try {
        const payload = {
          receiver: this.form.receiver,
          phone: this.form.phone,
          province: this.form.province,
          city: this.form.city,
          district: this.form.district,
          detail: this.form.detail,
          isDefault: this.form.isDefault
        }
        if (this.form.id) {
          await http.put('/address/update', { ...payload, id: this.form.id })
        } else {
          await http.post('/address/add', payload)
        }
        this.success = '保存成功'
        this.form.show = false
        await this.loadList()
      } catch (e) {
        this.error = errMsg(e, '保存失败')
      } finally {
        this.saving = false
      }
    },
    async setDefault (addr) {
      try {
        await http.put(`/address/setDefault/${addr.id}`)
        this.success = '已设为默认地址'
        await this.loadList()
      } catch (e) {
        this.error = errMsg(e, '操作失败')
      }
    },
    async remove (addr) {
      try {
        await http.delete(`/address/delete/${addr.id}`)
        this.success = '已删除'
        await this.loadList()
      } catch (e) {
        this.error = errMsg(e, '删除失败')
      }
    }
  }
}
</script>

<style scoped>
.card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 18px;
}
.card-head h2 { margin-bottom: 0; }

.empty { text-align: center; color: #999; padding: 30px 0; font-size: 14px; }

.addr-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 14px 4px;
  border-bottom: 1px solid #f0f4fb;
}
.addr-item:last-child { border-bottom: none; }

.addr-line1 { display: flex; align-items: center; gap: 12px; margin-bottom: 6px; }
.name { font-size: 15px; font-weight: 600; }
.phone { font-size: 14px; color: #666; }
.default-tag {
  font-size: 12px;
  color: #1e6fff;
  background: #e8f0ff;
  padding: 2px 8px;
  border-radius: 4px;
}
.addr-line2 { font-size: 14px; color: #666; }

.addr-ops { display: flex; gap: 14px; flex-shrink: 0; }
.link {
  border: none;
  background: none;
  color: #1e6fff;
  font-size: 13px;
  cursor: pointer;
  padding: 2px;
}
.link:hover { text-decoration: underline; }
.link.danger { color: #f5222d; }

.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 0 18px; }
.check-row { margin-top: 4px; }
.check-label { display: flex; align-items: center; gap: 8px; font-size: 14px; cursor: pointer; }
.hint { display: block; font-size: 12px; color: #999; margin-top: 4px; }
.form-actions { display: flex; gap: 12px; }
</style>
