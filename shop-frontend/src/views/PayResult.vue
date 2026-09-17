<template>
  <div class="pay-result">
    <div class="card" v-if="orderNo">
      <h2>支付结果</h2>
      <p class="line">订单号：<b class="order-no">{{ orderNo }}</b></p>
      <p class="line">支付状态：<span class="pay-tag" :class="'pay' + payStatus">{{ payStatusText }}</span></p>
      <p class="muted" v-if="loading">正在确认支付结果…</p>
      <p class="muted" v-else-if="payStatus === 2">支付成功 ✅ 我们会尽快为您发货</p>
      <p class="muted" v-else-if="payStatus === 0 || payStatus === 1">
        暂未检测到支付成功，请确认是否已完成付款，或稍后刷新查看
      </p>
      <p class="muted" v-else-if="payStatus === 3">该订单已关闭</p>
      <div class="btns">
        <button class="btn primary" @click="$router.push('/')">返回首页</button>
        <button class="btn ghost" @click="$router.push('/personal')">个人中心</button>
      </div>
    </div>
    <p v-else class="empty">缺少订单号</p>
  </div>
</template>

<script>
import { orderHttp, errMsg } from '../utils/request'

/**
 * 支付结果页：支付宝同步回跳（/pay/return 验签后重定向到这里）展示支付结果。
 * 主动调 /pay/query 拿最终状态：本地终态直接返回，非终态会去支付宝查询兜底。
 */
export default {
  name: 'PayResult',
  data () {
    return {
      orderNo: '',
      payStatus: 0,
      payStatusText: '未支付',
      loading: true
    }
  },
  created () {
    this.orderNo = this.$route.query.orderNo || ''
    if (this.orderNo) this.load()
  },
  methods: {
    async load () {
      this.loading = true
      try {
        const res = await orderHttp.get('/pay/query', { params: { orderNo: this.orderNo } })
        this.payStatus = res.data.payStatus
        this.payStatusText = res.data.payStatusText
      } catch (e) {
        this.payStatusText = errMsg(e, '查询失败')
      } finally {
        this.loading = false
      }
    }
  }
}
</script>

<style scoped>
.card {
  max-width: 560px;
  margin: 40px auto;
  background: #fff;
  border-radius: 10px;
  padding: 30px;
  box-shadow: 0 2px 10px rgba(30, 111, 255, 0.06);
}
.card h2 {
  font-size: 18px;
  color: #1e6fff;
  margin-bottom: 16px;
  border-left: 4px solid #1e6fff;
  padding-left: 10px;
}
.line { margin-bottom: 12px; font-size: 14px; }
.order-no { color: #1e6fff; letter-spacing: 1px; }
.pay-tag { display: inline-block; padding: 3px 14px; border-radius: 14px; font-size: 13px; }
.pay-tag.pay0 { color: #666; background: #f5f5f5; }
.pay-tag.pay1 { color: #ad6800; background: #fff7e6; }
.pay-tag.pay2 { color: #52a832; background: #f0f9eb; }
.pay-tag.pay3 { color: #999; background: #f0f0f0; }
.muted { font-size: 13px; color: #999; }
.btns { display: flex; gap: 10px; margin-top: 20px; }
.btn { padding: 8px 22px; border-radius: 6px; font-size: 14px; cursor: pointer; border: 1px solid #1e6fff; background: #fff; color: #1e6fff; }
.btn.primary { background: #1e6fff; color: #fff; }
.btn.ghost { color: #666; border-color: #ddd; }
.empty { text-align: center; color: #999; padding: 60px 0; }
</style>
