<template>
  <div class="sku-selector">
    <div v-for="dim in dims" :key="dim.key" class="dim">
      <span class="dim-name">{{ dim.name }}</span>
      <div class="dim-values">
        <span
          v-for="val in dim.values"
          :key="val"
          class="opt"
          :class="{ on: selected[dim.key] === val, off: isDisabled(dim.key, val) }"
          @click="pick(dim.key, val)"
        >{{ val }}</span>
      </div>
    </div>
  </div>
</template>

<script>
/**
 * 京东/淘宝式 SKU 分组规格选择器
 *
 * 特性：
 *  1. 按规格维度分组（颜色 / 内存 / 尺码…），每组内单选、可反选取消；
 *  2. 选中某个值后，即时计算并置灰「与当前选择组合不出有货 SKU」的选项（失效置灰）；
 *  3. 单选维度自动预选；传入 value 时按该 SKU 预选整组；
 *  4. 无规格商品（单 SKU）退化为直接选中默认 SKU。
 *
 * 事件：
 *  change({ sku, missing, priceRange })
 *    sku        当前已选中的 SKU（{psid,attrs,price,stock}），未选全时为 null
 *    missing    还未选中的规格维度名数组
 *    priceRange 有货 SKU 的价格区间 {min,max}，用于未选全时展示
 */
export default {
  name: 'SkuSelector',
  props: {
    /** SKU 列表 [{psid, attrs(json字符串), price, stock}] */
    skus: { type: Array, default: () => [] },
    /** 初始要预选的 SKU id（购物车换规格时传当前规格） */
    value: { type: [Number, String], default: null },
    /** 是否自动选中第一个有货的完整组合（商品详情页用，省一次点击） */
    autoSelect: { type: Boolean, default: false }
  },
  data () {
    return {
      selected: {}
    }
  },
  computed: {
    /** 把 attrs JSON 解析成对象，供维度/匹配计算 */
    parsed () {
      return this.skus.map(s => ({
        ...s,
        attrsObj: this.parseAttrs(s.attrs)
      }))
    },
    /** 按出现顺序整理出的规格维度 [{key, name, values}] */
    dims () {
      const order = []
      const byKey = {}
      for (const s of this.parsed) {
        for (const k of Object.keys(s.attrsObj)) {
          if (!byKey[k]) {
            byKey[k] = []
            order.push(k)
          }
          const v = s.attrsObj[k]
          if (!byKey[k].includes(v)) byKey[k].push(v)
        }
      }
      return order.map(k => ({ key: k, name: k, values: byKey[k] }))
    },
    complete () {
      return this.dims.every(d => this.selected[d.key] !== undefined)
    },
    /** 还未选择的维度名 */
    missing () {
      return this.dims.filter(d => this.selected[d.key] === undefined).map(d => d.name)
    },
    /** 当前完整选中且对应有货的 SKU */
    currentSku () {
      if (!this.dims.length) {
        // 无规格商品：默认第一个有货的
        return this.parsed.find(s => s.stock > 0) || null
      }
      if (!this.complete) return null
      const sel = this.selected
      return this.parsed.find(s =>
        s.stock > 0 && Object.keys(sel).every(k => s.attrsObj[k] === sel[k])
      ) || null
    },
    priceRange () {
      const prices = this.parsed.filter(s => s.stock > 0).map(s => Number(s.price))
      if (!prices.length) return null
      return { min: Math.min(...prices), max: Math.max(...prices) }
    }
  },
  watch: {
    skus: {
      handler () { this.init() },
      deep: true,
      immediate: true
    },
    value (v) {
      if (v !== null && v !== undefined && v !== '') this.preselect(v)
    }
  },
  methods: {
    parseAttrs (json) {
      if (!json) return {}
      try {
        const obj = JSON.parse(json)
        return obj && typeof obj === 'object' ? obj : {}
      } catch (e) {
        return {}
      }
    },
    /**
     * 选项 (key,val) 是否置灰。
     *
     * 置灰规则（避免"选死后卡死"）：
     *  1. 当前已选中的值永远可点（可反选取消），绝不置灰；
     *  2. 该值在所有有货 SKU 里都不存在 → 无货，置灰；
     *  3. 已选全（包括选出了一个临时无效组合）：放开所有选项，允许继续切换，
     *     否则默认选中第一套组合后其它规格全被置灰，形成死锁（用户改不了款式）；
     *  4. 未选全：才按「当前已选维度」严格过滤，指导用户选到有效组合。
     */
    isDisabled (key, val) {
      if (this.selected[key] === val) return false
      if (!this.parsed.some(s => s.stock > 0 && s.attrsObj[key] === val)) return true
      if (this.complete) return false
      const sel = this.selected
      return !this.parsed.some(s =>
        s.stock > 0 &&
        s.attrsObj[key] === val &&
        Object.keys(sel).every(k => k === key || sel[k] === undefined || s.attrsObj[k] === sel[k])
      )
    },
    pick (key, val) {
      if (this.isDisabled(key, val)) return
      const next = { ...this.selected }
      if (next[key] === val) {
        delete next[key] // 反选取消
      } else {
        next[key] = val
      }
      this.selected = next
      this.emitChange()
    },
    init () {
      if (this.value !== null && this.value !== undefined && this.value !== '') {
        this.preselect(this.value)
        return
      }
      if (this.autoSelect) {
        const first = this.parsed.find(s => s.stock > 0)
        if (first) {
          this.selected = { ...first.attrsObj }
          this.emitChange()
          return
        }
      }
      // 单值维度自动选中，省一次点击
      const auto = {}
      for (const dim of this.dims) {
        if (dim.values.length === 1) auto[dim.key] = dim.values[0]
      }
      this.selected = auto
      this.emitChange()
    },
    preselect (psid) {
      const s = this.parsed.find(x => String(x.psid) === String(psid))
      if (s) {
        this.selected = { ...s.attrsObj }
        this.emitChange()
      }
    },
    emitChange () {
      this.$emit('change', {
        sku: this.currentSku,
        missing: this.missing,
        priceRange: this.priceRange
      })
    }
  }
}
</script>

<style scoped>
.dim {
  display: flex;
  align-items: flex-start;
  gap: 14px;
  padding: 8px 0;
}
.dim-name {
  flex-shrink: 0;
  width: 52px;
  line-height: 30px;
  font-size: 13px;
  color: #999;
}
.dim-values {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}
.opt {
  min-width: 44px;
  text-align: center;
  padding: 6px 14px;
  border: 1px solid #d7e3f8;
  border-radius: 6px;
  font-size: 13px;
  color: #333;
  background: #fff;
  cursor: pointer;
  user-select: none;
  transition: all 0.15s;
}
.opt:hover { border-color: #1e6fff; color: #1e6fff; }
.opt.on {
  border-color: #1e6fff;
  color: #1e6fff;
  background: #e8f0ff;
  box-shadow: 0 0 0 1px #1e6fff inset;
  font-weight: 600;
}
.opt.off {
  color: #bbb;
  border-color: #eee;
  background: #f7f8fa;
  cursor: not-allowed;
  text-decoration: line-through;
}
.opt.off:hover { border-color: #eee; color: #bbb; }
</style>
