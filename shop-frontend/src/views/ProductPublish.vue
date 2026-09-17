<template>
  <div class="publish">
    <div class="card">
      <h2>{{ isEdit ? '编辑商品' : '发布商品' }}</h2>

      <!-- ① 商品图 + AI 生成 -->
      <div class="form-row">
        <label>商品图片</label>
        <div class="img-area">
          <div class="img-box" @click="pickFile">
            <img v-if="form.img" :src="photoUrl(form.img)" alt="商品图" />
            <div v-else class="img-empty">
              <span class="plus">+</span>
              <span>点击上传</span>
            </div>
            <div v-if="uploading" class="img-mask">上传中…</div>
          </div>
          <div class="img-side">
            <input
              ref="file"
              type="file"
              accept="image/*"
              class="hidden-file"
              @change="onFileChange"
            />
            <button class="btn ghost" :disabled="uploading" @click="pickFile">
              {{ form.img ? '重新上传' : '选择图片' }}
            </button>
            <button
              class="btn ai-btn"
              :disabled="!form.img || generating"
              @click="generateByImage"
            >
              {{ generating ? 'AI 生成中…' : '✨ AI 生成商品详情' }}
            </button>
            <p class="hint">
              上传图片后点「AI 生成」可由视觉模型自动填写名称、卖点和详情，
              生成结果只是草稿，请核对后再提交。
            </p>
          </div>
        </div>
      </div>

      <!-- ② 基本信息 -->
      <div class="form-row">
        <label>商品名称 <i class="req">*</i></label>
        <input v-model="form.pname" class="input" maxlength="64" placeholder="如：平台 无线蓝牙耳机 Pro" />
      </div>

      <div class="form-row">
        <label>副标题 / 卖点</label>
        <input v-model="form.subName" class="input" maxlength="128" placeholder="一句话说清卖点" />
      </div>

      <div class="form-row two-col">
        <div>
          <label>品牌</label>
          <input v-model="form.brandName" class="input" maxlength="32" placeholder="如：平台" />
        </div>
        <div>
          <label>类目 <i class="req">*</i></label>
          <select v-model="form.categoryId" class="input">
            <option :value="null">请选择类目</option>
            <option v-for="c in leafCategories" :key="c.cid" :value="c.cid">{{ c.path }}</option>
          </select>
        </div>
      </div>

      <!-- AI 生成的卖点标签：只作展示，点一下可追加到副标题 -->
      <div v-if="draft.sellingPoints && draft.sellingPoints.length" class="form-row">
        <label>AI 建议卖点（点击可填进副标题）</label>
        <div class="tags">
          <span
            v-for="(t, i) in draft.sellingPoints"
            :key="i"
            class="tag"
            @click="useSellingPoint(t)"
          >{{ t }}</span>
        </div>
      </div>

      <div class="form-row">
        <label>商品详情</label>
        <textarea
          v-model="form.detail"
          class="input detail-area"
          rows="8"
          placeholder="商品介绍，可由 AI 生成后修改"
        ></textarea>
      </div>

      <!-- ③ SKU -->
      <div class="form-row">
        <label>
          规格（SKU） <i class="req">*</i>
          <span class="label-tip">
            规格写法：<code>颜色:曜石黑;内存:8+128G</code>，没有多规格就留空表示默认
          </span>
        </label>
        <table class="sku-table">
          <thead>
            <tr>
              <th style="width:44%">规格组合</th>
              <th style="width:24%">价格(元)</th>
              <th style="width:22%">库存</th>
              <th style="width:10%"></th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="(s, i) in form.skus" :key="i">
              <td><input v-model="s.attrsText" class="input" placeholder="颜色:曜石黑;内存:8+128G" /></td>
              <td><input v-model.number="s.price" class="input" type="number" min="0" step="0.01" /></td>
              <td><input v-model.number="s.stock" class="input" type="number" min="0" step="1" /></td>
              <td class="center">
                <a class="del" :class="{ disabled: form.skus.length <= 1 }" @click="removeSku(i)">删除</a>
              </td>
            </tr>
          </tbody>
        </table>
        <button class="btn ghost add-sku" @click="addSku">+ 添加规格</button>
      </div>

      <div class="form-row">
        <label>状态</label>
        <label class="radio">
          <input v-model.number="form.status" type="radio" :value="1" /> 上架
        </label>
        <label class="radio">
          <input v-model.number="form.status" type="radio" :value="2" /> 下架
        </label>
      </div>

      <p v-if="error" class="tip-error">{{ error }}</p>
      <p v-if="success" class="tip-success">{{ success }}</p>

      <div class="actions">
        <button class="btn primary" :disabled="submitting" @click="submit">
          {{ submitting ? '提交中…' : (isEdit ? '保存修改' : '提交发布') }}
        </button>
        <button class="btn ghost" @click="$router.back()">返回</button>
      </div>
    </div>
  </div>
</template>

<script>
import { productHttp, errMsg } from '../utils/request'
import { photoUrl } from '../utils/config'
import { uploadFile } from '../utils/upload'

export default {
  name: 'ProductPublish',
  data () {
    return {
      uploading: false,
      generating: false,
      submitting: false,
      error: '',
      success: '',
      leafCategories: [],
      /** AI 生成的原始草稿，用于展示卖点标签 */
      draft: {},
      form: {
        pname: '',
        subName: '',
        brandName: '',
        categoryId: null,
        img: '',
        detail: '',
        status: 1,
        skus: [this.emptySku()]
      }
    }
  },
  computed: {
    isEdit () {
      return !!this.$route.query.pid
    }
  },
  created () {
    this.loadCategories()
    if (this.isEdit) {
      this.loadProduct()
    }
  },
  methods: {
    photoUrl,
    emptySku () {
      return { psid: null, attrsText: '', price: null, stock: null }
    },
    addSku () {
      this.form.skus.push(this.emptySku())
    },
    removeSku (i) {
      // 至少留一行，否则表单会变成没有规格可填
      if (this.form.skus.length <= 1) return
      this.form.skus.splice(i, 1)
    },

    /** 类目树拍平成叶子类目，路径串起来便于选择 */
    async loadCategories () {
      try {
        const res = await productHttp.get('/category/tree')
        const leaves = []
        const walk = (nodes, prefix) => {
          (nodes || []).forEach(n => {
            const path = prefix ? prefix + ' / ' + n.cname : n.cname
            if (n.children && n.children.length) {
              walk(n.children, path)
            } else {
              leaves.push({ cid: n.cid, path })
            }
          })
        }
        walk(res.data, '')
        this.leafCategories = leaves
      } catch (e) {
        this.error = errMsg(e, '类目加载失败')
      }
    },

    /** 编辑模式：回填已有商品与它的 SKU */
    async loadProduct () {
      try {
        const res = await productHttp.get(`/product/detail/${this.$route.query.pid}`)
        const { product, skus } = res.data
        this.form.pname = product.pname || ''
        this.form.subName = product.subName || ''
        this.form.brandName = product.brandName || ''
        this.form.categoryId = product.categoryId
        this.form.img = product.img || ''
        this.form.detail = product.detail || ''
        this.form.status = product.status || 1
        this.form.skus = (skus || []).map(s => ({
          psid: s.psid,
          attrsText: attrsToText(s.attrs),
          price: s.price,
          stock: s.stock
        }))
        if (!this.form.skus.length) this.form.skus = [this.emptySku()]
      } catch (e) {
        this.error = errMsg(e, '商品加载失败')
      }
    },

    pickFile () {
      if (this.uploading) return
      this.$refs.file.click()
    },

    async onFileChange (e) {
      const file = e.target.files && e.target.files[0]
      // 清空 input，否则同一个文件连续选两次不会触发 change
      e.target.value = ''
      if (!file) return
      if (!file.type.startsWith('image/')) {
        this.error = '请选择图片文件'
        return
      }
      this.error = ''
      this.uploading = true
      try {
        this.form.img = await uploadFile(file, 'product')
      } catch (err) {
        this.error = errMsg(err, '图片上传失败')
      } finally {
        this.uploading = false
      }
    },

    /** 把图片交给后端视觉模型，生成商品信息草稿回填表单 */
    async generateByImage () {
      if (!this.form.img) return
      this.error = ''
      this.generating = true
      try {
        const res = await productHttp.post('/product/ai/generate-draft', { img: this.form.img })
        const d = res.data || {}
        this.draft = d
        // 只覆盖有值的字段，模型没识别出来的保留用户已填内容
        if (d.pname) this.form.pname = d.pname
        if (d.subName) this.form.subName = d.subName
        if (d.brandName) this.form.brandName = d.brandName
        if (d.detail) this.form.detail = d.detail
        if (d.categoryId) this.form.categoryId = d.categoryId
        if (d.specNames && d.specNames.length) {
          this.applySpecNames(d.specNames)
        }
        this.success = 'AI 已生成草稿，请核对后提交'
      } catch (e) {
        this.error = errMsg(e, 'AI 生成失败')
      } finally {
        this.generating = false
      }
    },

    /** 用模型建议的规格维度名预填第一行 SKU 的规格，用户接着补值即可 */
    applySpecNames (names) {
      const only = this.form.skus.length === 1 && !this.form.skus[0].attrsText
      if (!only) return
      this.form.skus[0].attrsText = names.map(n => n + ':').join(';')
    },

    useSellingPoint (t) {
      const cur = this.form.subName || ''
      if (cur.includes(t)) return
      this.form.subName = cur ? cur + ' ' + t : t
    },

    /** 表单校验：返回 skus 数组或抛错 */
    buildSkus () {
      const skus = []
      for (let i = 0; i < this.form.skus.length; i++) {
        const s = this.form.skus[i]
        const price = Number(s.price)
        const stock = Number(s.stock)
        if (!(price >= 0) || s.price === null || s.price === '') {
          throw new Error(`第 ${i + 1} 行规格请填写价格`)
        }
        if (!Number.isInteger(stock) || stock < 0) {
          throw new Error(`第 ${i + 1} 行规格请填写库存（非负整数）`)
        }
        skus.push({
          psid: s.psid || undefined,
          attrs: parseAttrs(s.attrsText),
          price,
          stock
        })
      }
      return skus
    },

    async submit () {
      this.error = ''
      this.success = ''

      if (!this.form.pname.trim()) {
        this.error = '请填写商品名称'
        return
      }
      if (!this.form.categoryId) {
        this.error = '请选择商品类目'
        return
      }

      let skus
      try {
        skus = this.buildSkus()
      } catch (e) {
        this.error = e.message
        return
      }

      const body = {
        pname: this.form.pname.trim(),
        subName: this.form.subName.trim(),
        brandName: this.form.brandName.trim(),
        categoryId: this.form.categoryId,
        img: this.form.img,
        detail: this.form.detail,
        status: this.form.status,
        skus
      }

      this.submitting = true
      try {
        if (this.isEdit) {
          body.pid = Number(this.$route.query.pid)
          await productHttp.put('/product/update', body)
          this.success = '修改成功'
        } else {
          await productHttp.post('/product/add', body)
          this.success = '发布成功'
          this.resetForm()
        }
        window.scrollTo({ top: 0, behavior: 'smooth' })
      } catch (e) {
        this.error = errMsg(e, '提交失败')
      } finally {
        this.submitting = false
      }
    },

    resetForm () {
      this.form = {
        pname: '',
        subName: '',
        brandName: '',
        categoryId: null,
        img: '',
        detail: '',
        status: 1,
        skus: [this.emptySku()]
      }
      this.draft = {}
    }
  }
}

/** attrs JSON 字符串 → 表单里的 "k:v;k:v" 文本 */
function attrsToText (attrsJson) {
  if (!attrsJson) return ''
  try {
    const obj = typeof attrsJson === 'string' ? JSON.parse(attrsJson) : attrsJson
    return Object.keys(obj).map(k => k + ':' + obj[k]).join(';')
  } catch (e) {
    return ''
  }
}

/**
 * 表单文本 → attrs 对象
 * 分隔符放宽：中英文分号/逗号都认，空串表示「默认规格」存成 {}
 */
function parseAttrs (text) {
  const t = (text || '').trim()
  if (!t) return {}
  const result = {}
  t.split(/[;；,，]/).forEach(pair => {
    const p = pair.trim()
    if (!p) return
    const idx = p.search(/[:：]/)
    if (idx <= 0) {
      throw new Error(`规格「${p}」格式不对，应该写成 颜色:曜石黑 这样`)
    }
    const k = p.slice(0, idx).trim()
    const v = p.slice(idx + 1).trim()
    if (!k || !v) {
      throw new Error(`规格「${p}」格式不对，键和值都不能为空`)
    }
    result[k] = v
  })
  return result
}
</script>

<style scoped>
.publish { max-width: 900px; margin: 0 auto; }
.two-col { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; }
.req { color: #f5222d; font-style: normal; }
.label-tip { font-weight: 400; color: #999; margin-left: 8px; }
.label-tip code {
  background: #f4f6fb;
  padding: 1px 5px;
  border-radius: 3px;
  color: #5a6b8c;
}

/* 图片区 */
.img-area { display: flex; gap: 18px; align-items: flex-start; }
.img-box {
  position: relative;
  width: 170px;
  height: 170px;
  border: 1px dashed #c8d4ea;
  border-radius: 10px;
  background: #fafbfd;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  cursor: pointer;
  flex: none;
}
.img-box:hover { border-color: #1e6fff; }
.img-box img { max-width: 100%; max-height: 100%; object-fit: contain; }
.img-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  color: #9aa7bd;
  font-size: 13px;
}
.img-empty .plus { font-size: 30px; line-height: 1; }
.img-mask {
  position: absolute;
  inset: 0;
  background: rgba(255, 255, 255, 0.75);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  color: #1e6fff;
}
.hidden-file { display: none; }
.img-side { display: flex; flex-direction: column; gap: 10px; align-items: flex-start; }
.ai-btn {
  background: linear-gradient(135deg, #7b5cff, #a88bff);
  color: #fff;
  border: none;
}
.ai-btn:hover:not(:disabled) { background: linear-gradient(135deg, #6544e0, #9375ff); }
.hint { font-size: 12px; color: #9aa7bd; line-height: 1.6; max-width: 420px; }

/* 卖点标签 */
.tags { display: flex; flex-wrap: wrap; gap: 8px; }
.tag {
  background: #f0f0ff;
  color: #7b5cff;
  font-size: 12px;
  padding: 4px 10px;
  border-radius: 12px;
  cursor: pointer;
  transition: background 0.2s;
}
.tag:hover { background: #e2e0ff; }

.detail-area { resize: vertical; line-height: 1.7; font-family: inherit; }

/* SKU 表格 */
.sku-table { width: 100%; border-collapse: collapse; margin-bottom: 10px; }
.sku-table th {
  text-align: left;
  font-size: 12px;
  color: #666;
  font-weight: 500;
  padding: 6px 8px;
  background: #f7f9fc;
}
.sku-table td { padding: 5px 8px; }
.sku-table td.center { text-align: center; }
.sku-table .input { padding: 7px 10px; font-size: 13px; }
.del { font-size: 12px; color: #f5222d; cursor: pointer; }
.del.disabled { color: #ccc; cursor: not-allowed; }
.add-sku { font-size: 13px; padding: 7px 14px; }

.radio { font-size: 14px; color: #555; margin-right: 20px; cursor: pointer; }
.radio input { margin-right: 5px; }

.actions { display: flex; gap: 12px; margin-top: 22px; }

@media (max-width: 760px) {
  .two-col { grid-template-columns: 1fr; }
  .img-area { flex-direction: column; }
}
</style>
