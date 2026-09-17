<template>
  <div>
    <!-- Tab 切换 -->
    <div class="tabs">
      <button class="tab" :class="{ active: tab === 'center' }" @click="switchTab('center')">优惠券中心</button>
      <button class="tab" :class="{ active: tab === 'mine' }" @click="switchTab('mine')">我的优惠券</button>
    </div>

    <p v-if="error" class="tip-error">{{ error }}</p>
    <p v-if="success" class="tip-success">{{ success }}</p>

    <!-- ========== 优惠券中心：可领取的券 ========== -->
    <div v-if="tab === 'center'">
      <p v-if="loading" class="empty">加载中…</p>
      <p v-else-if="!centerList.length" class="empty">暂时没有可以领取的优惠券</p>

      <div v-for="c in centerList" :key="c.cid" class="coupon-card">
        <div class="coupon-left">
          <p class="discount">{{ discountText(c) }}</p>
          <p class="cond">{{ conditionText(c) }}</p>
        </div>
        <div class="coupon-mid">
          <p class="name">{{ c.name }}</p>
          <p class="valid">{{ validText(c) }}</p>
          <p class="stock">{{ isLoginReward(c) ? loginRewardText(c) : stockText(c) }}</p>
        </div>
        <div class="coupon-right">
          <button
            class="btn primary"
            :disabled="claimBtnDisabled(c)"
            @click="claim(c)"
          >{{ claimBtnText(c) }}</button>
        </div>
      </div>

      <div class="pager" v-if="centerList.length && centerTotal > centerList.length">
        <button class="btn ghost" :disabled="loading" @click="loadCenter()">加载更多</button>
      </div>
    </div>

    <!-- ========== 我的优惠券 ========== -->
    <div v-else>
      <div v-if="!store.isLoggedIn" class="empty">
        <p>登录后才能查看我的优惠券</p>
        <button class="btn primary" @click="$router.push('/login')">去登录</button>
      </div>

      <template v-else>
        <p v-if="loading" class="empty">加载中…</p>
        <p v-else-if="!myList.length" class="empty">还没有领取过优惠券，去「优惠券中心」看看吧</p>

        <div v-for="uc in myList" :key="uc.id" class="coupon-card mine">
          <div class="coupon-left">
            <p class="discount">{{ myDiscountText(uc) }}</p>
            <p class="cond">{{ myConditionText(uc) }}</p>
          </div>
          <div class="coupon-mid">
            <p class="name">{{ uc.couponName }}</p>
            <p class="valid">有效期：{{ formatTime(uc.validStart) }} ~ {{ formatTime(uc.validEnd) }}</p>
            <p class="stock">领取于 {{ formatTime(uc.getTime) }}</p>
          </div>
          <div class="coupon-right">
            <span class="status" :class="ucStatusClass(uc)">{{ ucStatus(uc) }}</span>
          </div>
        </div>

        <div class="pager" v-if="myList.length && myTotal > myList.length">
          <button class="btn ghost" :disabled="loading" @click="loadMy()">加载更多</button>
        </div>
      </template>
    </div>
  </div>
</template>

<script>
import store from '../store'
import { couponHttp, errMsg } from '../utils/request'
import { formatTime } from '../utils/config'

export default {
  name: 'Coupon',
  data () {
    return {
      store,
      tab: 'center',
      // 优惠券中心
      centerList: [],
      centerPage: 1,
      centerTotal: 0,
      // 我的优惠券
      myList: [],
      myPage: 1,
      myTotal: 0,
      loading: false,
      error: '',
      success: '',
      // 连续登录 streak 的"补拉"只做一次，避免死循环
      streakCatchUpDone: false
    }
  },
  created () {
    // 支持从不同入口落地到对应 Tab：?tab=mine 进"我的优惠券"，否则进"优惠券中心"
    this.tab = this.$route.query.tab === 'mine' ? 'mine' : 'center'
    if (this.tab === 'center') {
      this.loadCenter()
    } else if (store.isLoggedIn) {
      this.loadMy()
    }
  },
  methods: {
    formatTime,
    switchTab (tab) {
      this.tab = tab
      this.error = ''
      this.success = ''
      // 切到哪个页签，哪个页签还没有数据就加载
      // 注意：从「我的优惠券」入口(?tab=mine)进入时中心列表从未加载过，
      // 必须在这里补一次 loadCenter，否则优惠券中心会一直显示空
      if (tab === 'center' && !this.centerList.length) {
        this.loadCenter()
      } else if (tab === 'mine' && store.isLoggedIn && !this.myList.length) {
        this.loadMy()
      }
    },

    // ---------- 优惠券中心 ----------
    async loadCenter () {
      this.loading = true
      this.error = ''
      try {
        const res = await couponHttp.get('/center', { params: { page: this.centerPage, size: 10 } })
        const data = res.data || {}
        // 加载更多：追加而不是替换
        this.centerList = this.centerPage === 1
          ? (data.records || [])
          : this.centerList.concat(data.records || [])
        this.centerTotal = data.total || 0
        this.centerPage++
        // 连续登录天数现在由 MQ 消费端异步写 redis，刚登录/刷新后第一次进来可能还没写入，
        // 登录态下如果登录奖励券还是 0 天，延迟补拉一次让它自己追上
        this.maybeCatchUpStreak()
      } catch (e) {
        this.error = errMsg(e, '优惠券列表加载失败')
      } finally {
        this.loading = false
      }
    },

    // 登录奖励券显示 0 天时的延迟补拉（只补一次）。
    // 背景：登录成功只是把消息投递到 MQ，coupon 服务消费后才会把 streak 写进 redis，
    // 因此存在一个极短的"已登录但 streak 还没落库"窗口，这里延迟 800ms 再拉一次。
    maybeCatchUpStreak () {
      if (this.streakCatchUpDone || !store.isLoggedIn) return
      const reward = (this.centerList || []).find(c => c.grantType === 1)
      const need = reward && !reward.claimed && !reward.claimable && (reward.loginStreak || 0) < 1
      if (!need) return
      this.streakCatchUpDone = true
      setTimeout(() => {
        this.centerPage = 1
        this.centerList = []
        this.loadCenter()
      }, 800)
    },

    // ---------- 我的优惠券 ----------
    async loadMy () {
      this.loading = true
      this.error = ''
      try {
        const res = await couponHttp.get('/my', { params: { page: this.myPage, size: 10 } })
        const data = res.data || {}
        this.myList = this.myPage === 1
          ? (data.records || [])
          : this.myList.concat(data.records || [])
        this.myTotal = data.total || 0
        this.myPage++
      } catch (e) {
        this.error = errMsg(e, '我的优惠券加载失败')
      } finally {
        this.loading = false
      }
    },

    // ---------- 领取 ----------
    async claim (c) {
      if (!store.isLoggedIn) {
        if (window.confirm('登录后才能领取优惠券，现在去登录？')) {
          this.$router.push({ path: '/login', query: { redirect: '/coupon' } })
        }
        return
      }
      this.error = ''
      this.success = ''
      try {
        await couponHttp.post(`/claim/${c.cid}`)
        this.success = `「${c.name}」领取成功！去「我的优惠券」查看吧`
        // 刷新我的优惠券 + 刷新中心库存
        this.myPage = 1
        this.myList = []
        if (store.isLoggedIn) this.loadMy()
        this.centerPage = 1
        this.centerList = []
        this.loadCenter()
      } catch (e) {
        this.error = errMsg(e, '领取失败')
      }
    },

    // ---------- 展示文案 ----------
    // 优惠类型：1 无门槛 2 满减 3 折扣
    typeText (couponType) {
      if (couponType === 2) return '满减'
      if (couponType === 3) return '折扣'
      return '无门槛'
    },
    discountText (c) {
      if (c.couponType === 2) return `¥${c.discountValue}`
      if (c.couponType === 3) return `${c.discountValue / 10}折`
      return '无门槛'
    },
    conditionText (c) {
      if (c.couponType === 2) return `满${c.conditionPrice}可用`
      if (c.couponType === 3) return c.conditionPrice > 0 ? `满${c.conditionPrice}可用` : '全场可用'
      return '全场可用'
    },
    validText (c) {
      if (c.validType === 1) return `${formatTime(c.validStart)} ~ ${formatTime(c.validEnd)}`
      return `领取后 ${c.validDays || 0} 天内有效`
    },
    stockText (c) {
      if (c.total === -1) return '不限量'
      const left = c.remaining || 0
      return left > 0 ? `剩余 ${left} 张` : '已抢完'
    },

    // ---------- 登录奖励券（有领取条件） ----------
    // 后端返回 grantType=1 + needLoginDays/loginStreak/claimed/claimable
    isLoginReward (c) {
      return c.grantType === 1
    },
    loginRewardText (c) {
      if (c.claimed) return '已领取'
      if (c.claimable) return '条件已满足，可领取'
      if (!store.isLoggedIn) return `连续登录 ${c.needLoginDays || 7} 天可领取`
      return `连续登录 ${c.loginStreak || 0}/${c.needLoginDays || 7} 天`
    },
    // 手动券的时间状态：notstart 未开始 / active 可领取 / ended 已结束
    couponState (c) {
      if (c.validType === 1) {
        const now = Date.now()
        if (c.validStart && new Date(c.validStart).getTime() > now) return 'notstart'
        if (c.validEnd && new Date(c.validEnd).getTime() < now) return 'ended'
      }
      return 'active'
    },
    claimBtnText (c) {
      if (this.isLoginReward(c)) {
        if (!store.isLoggedIn) return '登录后领取'
        if (c.claimed) return '已领取'
        if (c.claimable) return '领取'
        return `再登 ${(c.needLoginDays || 7) - (c.loginStreak || 0)} 天`
      }
      const st = this.couponState(c)
      if (st === 'notstart') return '未开始'
      if (st === 'ended') return '已结束'
      return '领取'
    },
    claimBtnDisabled (c) {
      if (this.isLoginReward(c)) {
        return !store.isLoggedIn || !!c.claimed || !c.claimable
      }
      const st = this.couponState(c)
      if (st === 'notstart' || st === 'ended') return true
      return c.status !== 1 || (c.total !== -1 && c.remaining <= 0)
    },
    myDiscountText (uc) {
      if (uc.couponType === 2) return `¥${uc.discountValue}`
      if (uc.couponType === 3) return `${uc.discountValue / 10}折`
      return '无门槛'
    },
    myConditionText (uc) {
      if (uc.couponType === 2) return `满${uc.conditionPrice}可用`
      if (uc.couponType === 3) return uc.conditionPrice > 0 ? `满${uc.conditionPrice}可用` : '全场可用'
      return '全场可用'
    },
    statusText (useStatus) {
      if (useStatus === 2) return '已使用'
      if (useStatus === 3) return '已作废'
      return '未使用'
    },
    // 我的优惠券状态：已使用/已作废优先；未使用但过了失效时间 → 已过期
    ucStatus (uc) {
      if (uc.useStatus === 2) return '已使用'
      if (uc.useStatus === 3) return '已作废'
      if (uc.validEnd && new Date(uc.validEnd).getTime() < Date.now()) return '已过期'
      return '未使用'
    },
    ucStatusClass (uc) {
      if (uc.useStatus === 2) return 'st2'
      if (uc.useStatus === 3) return 'st3'
      if (uc.validEnd && new Date(uc.validEnd).getTime() < Date.now()) return 'st4'
      return 'st1'
    }
  }
}
</script>

<style scoped>
/* Tab */
.tabs { display: flex; gap: 10px; margin-bottom: 18px; }
.tab {
  padding: 8px 22px;
  border: 1px solid #d7e3f8;
  border-radius: 20px;
  background: #fff;
  color: #666;
  font-size: 14px;
  cursor: pointer;
  transition: all 0.2s;
}
.tab.active { background: #1e6fff; color: #fff; border-color: #1e6fff; }

.empty { text-align: center; color: #999; padding: 60px 0; font-size: 14px; }
.empty .btn { margin-top: 14px; }

/* 券卡片 */
.coupon-card {
  display: flex;
  align-items: center;
  background: #fff;
  border-radius: 10px;
  box-shadow: 0 2px 10px rgba(30, 111, 255, 0.08);
  margin-bottom: 14px;
  overflow: hidden;
  border: 1px solid #f0f4fb;
}
.coupon-card .coupon-left {
  width: 130px;
  flex-shrink: 0;
  background: linear-gradient(135deg, #fff7e6, #ffe7ba);
  border-right: 1px dashed #e8d5a8;
  text-align: center;
  padding: 18px 8px;
  align-self: stretch;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 4px;
}
.coupon-card.mine .coupon-left { background: linear-gradient(135deg, #e8f0ff, #cfe3ff); border-right-color: #c0d4f5; }
.discount { font-size: 22px; font-weight: 700; color: #f5222d; }
.coupon-card.mine .discount { color: #1e6fff; }
.cond { font-size: 12px; color: #ad6800; }
.coupon-card.mine .cond { color: #4a7dd0; }

.coupon-mid { flex: 1; padding: 14px 18px; }
.name { font-size: 15px; font-weight: 600; margin-bottom: 6px; }
.valid { font-size: 12px; color: #999; margin-bottom: 4px; }
.stock { font-size: 12px; color: #bbb; }

.coupon-right { padding: 0 18px; flex-shrink: 0; }
.status {
  font-size: 13px;
  padding: 4px 12px;
  border-radius: 14px;
  white-space: nowrap;
}
.status.st1 { color: #1e6fff; background: #e8f0ff; }
.status.st2 { color: #999; background: #f0f0f0; }
.status.st3 { color: #f5222d; background: #fff1f0; }
.status.st4 { color: #999; background: #f5f5f5; text-decoration: line-through; }

.pager { text-align: center; margin-top: 16px; }
</style>
