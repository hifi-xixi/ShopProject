<template>
  <div>
    <div class="page-head">
      <h2>我的订单</h2>
      <div class="tabs">
        <span
          v-for="t in tabs"
          :key="t.key"
          class="tab"
          :class="{ active: tab === t.key }"
          @click="switchTab(t.key)"
        >{{ t.label }}</span>
      </div>
    </div>

    <p v-if="error" class="tip-error">{{ error }}</p>
    <p v-if="success" class="tip-success">{{ success }}</p>
    <p v-if="loading" class="empty">加载中…</p>

    <template v-else-if="orders.length">
      <div v-for="o in orders" :key="o.orderNo" class="card order-card">
        <!-- 订单头：订单号 + 时间 + 状态 -->
        <div class="order-head">
          <span class="order-no">订单号：{{ o.orderNo }}</span>
          <span class="time">{{ formatTime(o.createTime) }}</span>
          <span class="pay-tag" :class="'pay' + o.payStatus">{{ o.payStatusText }}</span>
          <span class="status-tag" :class="'st' + o.status">{{ o.statusText }}</span>
        </div>

        <!-- 商品项 -->
        <div v-if="o.items && o.items.length" class="items">
          <div v-for="it in o.items" :key="it.psid" class="item">
            <img :src="productImgUrl(it)" class="pic" alt="商品图" />
            <div class="info">
              <p class="name">{{ it.productName }}</p>
              <p class="attrs">{{ it.attrsText }}</p>
              <p class="price">¥{{ it.price }} × {{ it.cnt }}</p>
            </div>
            <div class="subtotal">¥{{ it.subtotal }}</div>
          </div>
        </div>

        <!-- 订单脚：金额 + 操作 -->
        <div class="order-foot">
          <div class="amounts">
            <span v-if="Number(o.discountAmount) > 0" class="discount">优惠：-¥{{ o.discountAmount }}</span>
            <span class="amount">实付：<b>¥{{ o.totalAmount }}</b></span>
          </div>
          <div class="actions">
            <button v-if="canPay(o)" class="btn primary" :disabled="paying === o.orderNo" @click="pay(o)">
              {{ paying === o.orderNo ? '跳转收银台…' : '去支付' }}
            </button>
            <button v-if="canCancel(o)" class="btn danger" @click="cancel(o)">取消订单</button>
          </div>
        </div>
      </div>

      <div class="pager" v-if="hasMore">
        <button class="btn ghost" :disabled="loadingMore" @click="load()">
          {{ loadingMore ? '加载中…' : '加载更多' }}
        </button>
      </div>
    </template>

    <p v-else class="empty">
      还没有订单，<a class="link" @click="$router.push('/')">去逛逛 →</a>
    </p>
  </div>
</template>

<script>
import { orderHttp, errMsg } from '../utils/request'
import { productImgUrl, formatTime } from '../utils/config'

export default {
  name: 'MyOrders',
  data () {
    return {
      tabs: [
        { key: null, label: '全部' },
        { key: 0, label: '待支付' },
        { key: 2, label: '已支付' },
        { key: 3, label: '已关闭' }
      ],
      tab: null,
      orders: [],
      page: 1,
      size: 5,
      total: 0,
      loading: false,
      loadingMore: false,
      paying: '',
      error: '',
      success: ''
    }
  },
  computed: {
    hasMore () {
      return this.orders.length < this.total
    }
  },
  created () {
    this.load()
  },
  methods: {
    productImgUrl,
    formatTime,
    switchTab (key) {
      if (this.tab === key) return
      this.tab = key
      this.page = 1
      this.orders = []
      this.load()
    },
    // 去支付：订单已确认(扣库存完成)且未支付/支付中
    canPay (o) {
      return o.status === 2 && (o.payStatus === 0 || o.payStatus === 1)
    },
    // 取消订单：未支付且不是下单失败的
    canCancel (o) {
      return o.payStatus === 0 && o.status !== 3
    },
    async load () {
      if (this.loading || this.loadingMore) return
      if (this.page === 1) this.loading = true
      else this.loadingMore = true
      this.error = ''
      this.success = ''
      try {
        const params = { page: this.page, size: this.size }
        if (this.tab !== null) params.payStatus = this.tab
        const res = await orderHttp.get('/list', { params })
        const data = res.data || {}
        this.orders = this.page === 1
          ? (data.records || [])
          : this.orders.concat(data.records || [])
        this.total = data.total || 0
        this.page++
      } catch (e) {
        this.error = errMsg(e, '订单列表加载失败')
      } finally {
        this.loading = false
        this.loadingMore = false
      }
    },
    async pay (o) {
      this.error = ''
      this.success = ''
      this.paying = o.orderNo
      try {
        const res = await orderHttp.post('/pay/prepay', { orderNo: o.orderNo })
        const form = res.data || ''
        if (!form) throw new Error('未获取到支付表单')
        const div = document.createElement('div')
        div.innerHTML = form
        document.body.appendChild(div)
        const f = div.querySelector('form')
        if (f) {
          f.submit()
        } else {
          document.body.removeChild(div)
          throw new Error('支付表单格式异常')
        }
      } catch (e) {
        this.error = errMsg(e, '发起支付失败')
        this.paying = ''
      }
    },
    async cancel (o) {
      if (!window.confirm('确定取消该订单吗？取消后会释放库存并退还优惠券。')) return
      this.error = ''
      this.success = ''
      try {
        await orderHttp.post('/pay/close', { orderNo: o.orderNo })
        this.success = '订单已取消'
        // 刷新当前列表
        this.page = 1
        this.orders = []
        await this.load()
      } catch (e) {
        this.error = errMsg(e, '取消订单失败')
      }
    }
  }
}
</script>

<style scoped>
.page-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 18px;
}
.page-head h2 {
  font-size: 20px;
  color: #1e6fff;
  border-left: 4px solid #1e6fff;
  padding-left: 10px;
}
.tabs { display: flex; gap: 10px; }
.tab {
  padding: 6px 18px;
  border: 1px solid #d7e3f8;
  border-radius: 20px;
  background: #fff;
  color: #666;
  font-size: 13px;
  cursor: pointer;
  transition: all 0.2s;
}
.tab.active { background: #1e6fff; color: #fff; border-color: #1e6fff; }

.empty { text-align: center; color: #999; padding: 60px 0; font-size: 14px; }
.link { color: #1e6fff; cursor: pointer; }

.order-head {
  display: flex;
  align-items: center;
  gap: 14px;
  font-size: 13px;
  color: #666;
  padding-bottom: 12px;
  border-bottom: 1px solid #f4f6f9;
  flex-wrap: wrap;
}
.order-no { color: #1e6fff; font-weight: 600; letter-spacing: 0.5px; }
.time { color: #999; }
.pay-tag { margin-left: auto; }
.pay-tag, .status-tag { padding: 2px 10px; border-radius: 12px; font-size: 12px; }
.pay-tag.pay0 { color: #ad6800; background: #fff7e6; }
.pay-tag.pay1 { color: #ad6800; background: #fff7e6; }
.pay-tag.pay2 { color: #52a832; background: #f0f9eb; }
.pay-tag.pay3 { color: #999; background: #f0f0f0; }
.status-tag.st1 { color: #ad6800; background: #fff7e6; }
.status-tag.st2 { color: #52a832; background: #f0f9eb; }
.status-tag.st3 { color: #f5222d; background: #fff1f0; }

.items { padding: 6px 0; }
.item {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 10px 0;
  border-bottom: 1px solid #f7f9fc;
}
.item:last-child { border-bottom: none; }
.pic {
  width: 60px;
  height: 60px;
  border-radius: 8px;
  object-fit: cover;
  background: #f0f4fb;
}
.info { flex: 1; }
.name { font-size: 14px; font-weight: 600; margin-bottom: 4px; }
.attrs { font-size: 12px; color: #999; margin-bottom: 6px; }
.price { font-size: 13px; color: #666; }
.subtotal { font-size: 14px; color: #333; font-weight: 600; }

.order-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-top: 12px;
}
.amounts { display: flex; align-items: baseline; gap: 14px; }
.discount { font-size: 13px; color: #f5222d; }
.amount { font-size: 14px; color: #333; }
.amount b { color: #f5222d; font-size: 19px; }
.actions { display: flex; gap: 10px; }

.pager { text-align: center; margin-top: 16px; }
</style>
