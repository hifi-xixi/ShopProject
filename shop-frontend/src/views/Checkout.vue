<template>
  <div class="checkout">
    <p v-if="error" class="tip-error">{{ error }}</p>
    <p v-if="loading" class="empty">加载中…</p>

    <!-- 提交成功：显示订单号 + 轮询异步状态 + 支付宝支付 -->
    <template v-if="submitted">
      <div class="card">
        <h2>订单提交成功</h2>
        <p class="line">订单号：<b class="order-no">{{ orderNo }}</b></p>
        <p class="line">应付金额：<span class="amount">¥{{ totalAmount }}</span></p>
        <p class="line">
          订单状态：<span class="status-tag" :class="'st' + status">{{ statusText }}</span>
        </p>
        <p class="line" v-if="payStatus !== undefined">
          支付状态：<span class="pay-tag" :class="'pay' + payStatus">{{ payStatusText }}</span>
        </p>
        <p class="muted" v-if="status === 1">
          订单已进入消息队列，正在异步扣减库存…（最多等 30 秒）
        </p>
        <p class="muted" v-else-if="status === 2">
          库存扣减完成，订单已确认 ✅
        </p>
        <p class="muted" v-else-if="status === 3">
          库存不足或下单失败，可调整数量后重新下单
        </p>
        <div class="btns">
          <button
            v-if="status !== 3 && payStatus !== 2"
            class="btn primary"
            :disabled="paying"
            @click="payNow"
          >{{ paying ? '跳转收银台…' : '立即支付' }}</button>
          <button v-if="status !== 3 && payStatus === 2" class="btn primary" @click="go('/')">返回首页</button>
          <button v-if="status === 3" class="btn primary" @click="go('/cart')">返回购物车</button>
          <button class="btn ghost" @click="go('/')">继续逛逛</button>
        </div>
      </div>
    </template>

    <!-- 结算表单 -->
    <template v-else>
      <!-- 收货地址 -->
      <div class="card">
        <h2>收货信息</h2>
        <template v-if="addressList.length">
          <select v-model="addressId" class="input">
            <option v-for="a in addressList" :key="a.id" :value="a.id">
              {{ a.receiver }} {{ a.phone }} · {{ addrText(a) }}
            </option>
          </select>
        </template>
        <template v-else>
          <p class="muted">
            还没有收货地址，<a class="link" @click="$router.push('/address')">去添加 →</a>
          </p>
        </template>
      </div>

      <!-- 商品清单 -->
      <div class="card">
        <h2>商品清单</h2>
        <p v-if="!rows.length" class="empty">没有选中的商品</p>
        <template v-else>
          <div v-for="it in rows" :key="it.psid" class="row">
            <img :src="productImgUrl(it)" class="pic" alt="商品图" />
            <div class="info">
              <p class="name">{{ it.productName }}</p>
              <p class="attrs">{{ it.attrsText }}</p>
              <p class="price">¥{{ it.price }}</p>
            </div>
            <div class="qty">× {{ it.cnt }}</div>
            <div class="subtotal">¥{{ (Number(it.price) * it.cnt).toFixed(2) }}</div>
          </div>

          <!-- 优惠券选择 -->
          <div class="coupon-row">
            <label class="coupon-label">优惠券</label>
            <select v-model="couponId" class="input coupon-select">
              <option :value="null">不使用优惠券</option>
              <option v-for="c in usableCoupons" :key="c.id" :value="c.id">
                {{ c.couponName }}（{{ couponDesc(c) }}）
              </option>
            </select>
            <span v-if="!couponsLoaded" class="muted">优惠券加载中…</span>
          </div>

          <div class="sum">
            <span class="sum-line" v-if="discountAmount > 0">
              商品总额：<span class="amount">¥{{ total.toFixed(2) }}</span>
              <span class="discount">-¥{{ discountAmount.toFixed(2) }}</span>
            </span>
            <span class="sum-line">实付：<span class="amount">¥{{ payable.toFixed(2) }}</span></span>
          </div>
        </template>
      </div>

      <button
        class="btn primary pay"
        :disabled="!rows.length || submitting"
        @click="submit"
      >{{ submitting ? '提交中…' : '提交订单' }}</button>
    </template>
  </div>
</template>

<script>
import store from '../store'
import { http, productHttp, orderHttp, couponHttp, errMsg } from '../utils/request'
import { productImgUrl } from '../utils/config'

export default {
  name: 'Checkout',
  data () {
    return {
      store,
      mode: 'buy',
      rows: [],
      addressList: [],
      addressId: null,
      coupons: [],
      couponsLoaded: false,
      couponId: null,
      orderNo: '',
      totalAmount: 0,
      status: 1,
      statusText: '待处理',
      payStatus: 0,
      payStatusText: '未支付',
      paying: false,
      submitted: false,
      submitting: false,
      loading: false,
      error: '',
      pollTimer: null,
      pollCount: 0
    }
  },
  computed: {
    total () {
      return this.rows.reduce((sum, it) => sum + Number(it.price) * it.cnt, 0)
    },
    // 当前可用优惠券（未使用 + 在有效期内 + 满足满减门槛），按可省金额倒序
    usableCoupons () {
      return this.coupons
        .filter(c => this.usable(c))
        .sort((a, b) => this.couponDiscount(b) - this.couponDiscount(a))
    },
    // 选中券的抵扣金额（前端预估，最终以后端结算为准）
    discountAmount () {
      const c = this.coupons.find(x => x.id === this.couponId)
      if (!c || !this.usable(c)) return 0
      return this.couponDiscount(c)
    },
    payable () {
      return Math.max(this.total - this.discountAmount, 0.01)
    }
  },
  created () {
    this.mode = this.$route.query.from === 'cart' ? 'cart' : 'buy'
    this.load()
  },
  beforeDestroy () {
    clearInterval(this.pollTimer)
  },
  methods: {
    productImgUrl,
    go (path) {
      this.$router.push(path)
    },
    addrText (a) {
      return [a.province, a.city, a.district, a.detail].filter(Boolean).join(' ')
    },
    async load () {
      this.loading = true
      try {
        if (this.mode === 'cart') {
          // 购物车入口：取勾选的条目
          const res = await productHttp.get('/car/list')
          this.rows = (res.data || [])
            .filter(it => it.selected === 1)
            .map(it => ({
              psid: it.psid,
              productId: it.productId,
              productName: it.productName,
              productImg: it.productImg,
              attrsText: it.attrsText,
              price: it.price,
              cnt: it.cnt
            }))
        } else {
          // 立即购买入口：单个 SKU
          const { pid, psid, cnt } = this.$route.query
          const res = await productHttp.get('/product/detail/' + pid)
          const sku = (res.data.skus || []).find(s => s.psid === Number(psid))
          if (!sku) {
            this.error = '商品规格不存在'
            return
          }
          this.rows = [{
            psid: sku.psid,
            productId: res.data.product.pid,
            productName: res.data.product.pname,
            productImg: res.data.product.img,
            attrsText: this.attrsText(sku.attrs),
            price: sku.price,
            cnt: Number(cnt || 1)
          }]
        }

        // 收货地址（用户服务返回裸数组，不走 orderHttp 的 R 解包）
        const addrRes = await http.get('/address/list')
        this.addressList = addrRes.data || []
        const def = this.addressList.find(a => a.isDefault === 1) || this.addressList[0]
        if (def) this.addressId = def.id

        // 可用优惠券（不阻塞结算：加载失败不影响下单，只提示）
        this.loadCoupons()
      } catch (e) {
        this.error = errMsg(e, '结算信息加载失败')
      } finally {
        this.loading = false
      }
    },
    // 加载我的优惠券并过滤出当前订单可用的；默认选可省最多的那张
    async loadCoupons () {
      this.couponsLoaded = false
      try {
        const res = await couponHttp.get('/my', { params: { page: 1, size: 50 } })
        const records = (res.data && res.data.records) || []
        this.coupons = records
        const best = records.filter(c => this.usable(c))
          .sort((a, b) => this.couponDiscount(b) - this.couponDiscount(a))[0]
        if (best) this.couponId = best.id
      } catch (e) {
        // 券加载失败不阻断结算，保持不用券
      } finally {
        this.couponsLoaded = true
      }
    },
    // 券是否可用于当前订单：未使用 + 在有效期内 + 满减门槛满足
    usable (c) {
      if (!c || c.useStatus !== 1) return false
      const now = Date.now()
      if (c.validStart && new Date(c.validStart).getTime() > now) return false
      if (c.validEnd && new Date(c.validEnd).getTime() < now) return false
      if (c.couponType === 2 && Number(c.conditionPrice) > 0 && this.total < Number(c.conditionPrice)) return false
      return true
    },
    // 券的预估抵扣金额：1 无门槛 / 2 满减 = 直减 discountValue；3 折扣 = 折数(95=9.5折)
    couponDiscount (c) {
      const total = this.total
      if (c.couponType === 3) {
        const rate = Number(c.discountValue) / 100
        return Math.min(Math.round(total * (1 - rate) * 100) / 100, total)
      }
      return Math.min(Number(c.discountValue) || 0, total)
    },
    // 下拉展示：满减 / 折扣 / 无门槛 文案
    couponDesc (c) {
      if (c.couponType === 2) return `满${c.conditionPrice}减${c.discountValue}`
      if (c.couponType === 3) return `${c.discountValue / 10}折`
      return '无门槛'
    },
    attrsText (attrsJson) {
      try {
        const map = JSON.parse(attrsJson || '{}')
        return Object.keys(map).map(k => `${k}:${map[k]}`).join(' ')
      } catch (e) {
        return attrsJson || '默认'
      }
    },
    async submit () {
      if (!this.rows.length) {
        this.error = '没有选中的商品'
        return
      }
      if (!this.addressId) {
        this.error = '请先选择收货地址'
        return
      }
      this.submitting = true
      this.error = ''
      try {
        const res = await orderHttp.post('/create', {
          items: this.rows.map(it => ({ psid: it.psid, cnt: it.cnt })),
          addressId: this.addressId,
          couponId: this.couponId || null
        })
        this.orderNo = res.data.orderNo
        this.totalAmount = res.data.totalAmount
        this.payStatus = 0
        this.payStatusText = '未支付'
        this.submitted = true
        this.startPoll()
      } catch (e) {
        this.error = errMsg(e, '订单提交失败')
      } finally {
        this.submitting = false
      }
    },
    // 支付宝支付：后端返回收银台 form，插入页面自动提交（浏览器跳转支付宝）
    async payNow () {
      if (this.paying) return
      this.paying = true
      this.error = ''
      try {
        const res = await orderHttp.post('/pay/prepay', { orderNo: this.orderNo })
        const form = res.data || ''
        if (!form) {
          throw new Error('未获取到支付表单')
        }
        const div = document.createElement('div')
        div.innerHTML = form
        document.body.appendChild(div)
        const f = div.querySelector('form')
        if (f) {
          f.submit() // 页面即将跳转支付宝收银台
        } else {
          document.body.removeChild(div)
          throw new Error('支付表单格式异常')
        }
      } catch (e) {
        this.error = errMsg(e, '发起支付失败')
        this.paying = false
      }
    },
    // 下单是异步的：请求返回时库存还没扣，轮询 detail 看 status 从 1 → 2/3
    startPoll () {
      clearInterval(this.pollTimer)
      this.pollCount = 0
      this.pollTimer = setInterval(() => this.poll(), 1500)
    },
    async poll () {
      if (++this.pollCount > 20) {
        clearInterval(this.pollTimer)
        return
      }
      try {
        const res = await orderHttp.get('/detail/' + this.orderNo)
        this.status = res.data.status
        this.statusText = res.data.statusText
        if (typeof res.data.payStatus !== 'undefined') {
          this.payStatus = res.data.payStatus
          this.payStatusText = res.data.payStatusText
        }
        if (res.data.status !== 1) {
          clearInterval(this.pollTimer)
        }
      } catch (e) {
        // 轮询失败忽略，下轮再试
      }
    }
  }
}
</script>

<style scoped>
.card h2 {
  font-size: 17px;
  color: #1e6fff;
  margin-bottom: 14px;
  border-left: 4px solid #1e6fff;
  padding-left: 10px;
}
.muted { font-size: 13px; color: #999; }
.link { color: #1e6fff; cursor: pointer; }

.row {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 10px 0;
  border-bottom: 1px solid #f4f6f9;
}
.row:last-child { border-bottom: none; }
.pic {
  width: 72px;
  height: 72px;
  border-radius: 8px;
  object-fit: cover;
  background: #f0f4fb;
}
.info { flex: 1; }
.name { font-size: 15px; font-weight: 600; margin-bottom: 4px; }
.attrs { font-size: 12px; color: #999; margin-bottom: 6px; }
.price { font-size: 15px; color: #f5222d; font-weight: 700; }
.qty { font-size: 15px; color: #666; }
.subtotal { font-size: 15px; color: #333; font-weight: 600; }

/* 优惠券选择 */
.coupon-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 0;
  border-top: 1px solid #f4f6f9;
}
.coupon-label { font-size: 14px; color: #666; flex-shrink: 0; }
.coupon-select { width: 100%; }

.sum {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 6px;
  text-align: right;
  font-size: 15px;
  border-top: 1px solid #f0f4fb;
  padding-top: 14px;
}
.sum-line { font-size: 15px; color: #333; }
.sum-line .discount { color: #f5222d; font-size: 14px; margin-left: 6px; }
.amount { color: #f5222d; font-size: 20px; font-weight: 700; }

.pay {
  width: 100%;
  padding: 13px;
  font-size: 16px;
  margin-top: 6px;
}

/* 提交成功 */
.line { margin-bottom: 10px; font-size: 14px; }
.order-no { color: #1e6fff; font-size: 16px; letter-spacing: 1px; }
.status-tag {
  display: inline-block;
  padding: 3px 14px;
  border-radius: 14px;
  font-size: 13px;
}
.status-tag.st1 { color: #ad6800; background: #fff7e6; }
.status-tag.st2 { color: #52a832; background: #f0f9eb; }
.status-tag.st3 { color: #f5222d; background: #fff1f0; }
.pay-tag { display: inline-block; padding: 3px 14px; border-radius: 14px; font-size: 13px; }
.pay-tag.pay0 { color: #666; background: #f5f5f5; }
.pay-tag.pay1 { color: #ad6800; background: #fff7e6; }
.pay-tag.pay2 { color: #52a832; background: #f0f9eb; }
.pay-tag.pay3 { color: #999; background: #f0f0f0; }
.btns { display: flex; gap: 10px; margin-top: 18px; }

.empty { text-align: center; color: #999; padding: 40px 0; font-size: 14px; }
</style>
