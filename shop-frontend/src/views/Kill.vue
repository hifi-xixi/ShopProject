<template>
  <div class="kill">
    <div class="page-head">
      <h2>限时秒杀</h2>
      <span class="muted">手慢无 · 每人限购</span>
    </div>

    <p v-if="error" class="tip-error">{{ error }}</p>
    <p v-if="success" class="tip-success">{{ success }}</p>
    <p v-if="loading" class="empty">加载中…</p>

    <template v-else-if="activities.length">
      <div v-for="a in activities" :key="a.activityId" class="card act-card">
        <div class="act-main">
          <div class="act-info">
            <p class="name">{{ a.activityName }}</p>
            <p class="time">⏰ {{ formatTime(a.startTime) }} ~ {{ formatTime(a.endTime) }}</p>
            <p class="meta">库存：<b>{{ a.remainingStock }}</b> / {{ a.killCount }} · 限购 {{ a.limitCount }} 件</p>
          </div>
          <div class="act-right">
            <p class="price">¥<b>{{ a.killPrice }}</b></p>
            <span class="status-tag" :class="'st' + a.activityStatus">{{ a.statusText }}</span>
            <button
              v-if="a.activityStatus === 1"
              class="btn primary"
              :disabled="buying === a.activityId"
              @click="buy(a)"
            >{{ buying === a.activityId ? '抢购中…' : '立即抢购' }}</button>
            <button v-else class="btn ghost" disabled>{{ a.activityStatus === 0 ? '未开始' : '已结束' }}</button>
          </div>
        </div>
      </div>
    </template>

    <p v-else class="empty">暂无秒杀活动，敬请期待</p>
  </div>
</template>

<script>
import store from '../store'
import { killHttp, http, errMsg } from '../utils/request'
import { formatTime } from '../utils/config'

/**
 * 秒杀页：浏览进行中/未开始的活动，点击"立即抢购"下单。
 * 抢购成功后订单进入"待支付"，5 分钟内未支付会被自动关闭（回补库存）。
 */
export default {
  name: 'Kill',
  data () {
    return {
      store,
      activities: [],
      loading: false,
      buying: '',
      error: '',
      success: ''
    }
  },
  created () {
    this.load()
  },
  methods: {
    formatTime,
    async load () {
      this.loading = true
      try {
        const res = await killHttp.get('/activity/list')
        this.activities = res.data || []
      } catch (e) {
        this.error = errMsg(e, '秒杀活动加载失败')
      } finally {
        this.loading = false
      }
    },
    async buy (a) {
      if (!store.isLoggedIn) {
        this.$router.push({ path: '/login', query: { redirect: this.$route.fullPath } })
        return
      }
      this.error = ''
      this.success = ''
      this.buying = a.activityId
      try {
        // 取默认地址（用户服务返回裸数组，不走 R 解包）
        const addrRes = await http.get('/address/list')
        const list = addrRes.data || []
        const def = list.find(x => x.isDefault === 1) || list[0]
        if (!def) {
          throw new Error('请先在个人中心添加收货地址')
        }
        const res = await killHttp.post('/order/create', {
          activityId: a.activityId,
          addressId: def.id,
          productCount: 1
        })
        const data = res.data || {}
        this.success = `🎉 抢购成功！订单号 ${data.orderId}，应付 ¥${data.totalPrice}，请在 5 分钟内完成支付`
        this.load()
      } catch (e) {
        this.error = errMsg(e, '抢购失败')
      } finally {
        this.buying = ''
      }
    }
  }
}
</script>

<style scoped>
.page-head {
  display: flex;
  align-items: baseline;
  gap: 12px;
  margin-bottom: 18px;
}
.page-head h2 {
  font-size: 20px;
  color: #1e6fff;
  border-left: 4px solid #1e6fff;
  padding-left: 10px;
}
.muted { font-size: 13px; color: #999; }
.tip-error { color: #f5222d; background: #fff1f0; padding: 10px 14px; border-radius: 6px; font-size: 13px; }
.tip-success { color: #52a832; background: #f0f9eb; padding: 10px 14px; border-radius: 6px; font-size: 13px; }
.empty { text-align: center; color: #999; padding: 60px 0; font-size: 14px; }

.act-card { padding: 18px 20px; margin-bottom: 14px; }
.act-main {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}
.act-info { flex: 1; }
.act-info .name { font-size: 17px; font-weight: 700; color: #333; margin-bottom: 8px; }
.act-info .time { font-size: 13px; color: #666; margin-bottom: 6px; }
.act-info .meta { font-size: 13px; color: #999; }
.act-info .meta b { color: #f5222d; }

.act-right { display: flex; flex-direction: column; align-items: flex-end; gap: 8px; }
.price { font-size: 15px; color: #f5222d; }
.price b { font-size: 26px; font-weight: 800; }
.status-tag { padding: 2px 10px; border-radius: 12px; font-size: 12px; }
.status-tag.st0 { color: #ad6800; background: #fff7e6; }
.status-tag.st1 { color: #f5222d; background: #fff1f0; }
.status-tag.st2 { color: #999; background: #f0f0f0; }

.btn { padding: 8px 24px; border-radius: 6px; font-size: 14px; cursor: pointer; border: 1px solid #1e6fff; background: #fff; color: #1e6fff; }
.btn.primary { background: #1e6fff; color: #fff; }
.btn.ghost { color: #999; border-color: #ddd; cursor: not-allowed; }
.btn:disabled { opacity: 0.6; cursor: not-allowed; }
</style>
