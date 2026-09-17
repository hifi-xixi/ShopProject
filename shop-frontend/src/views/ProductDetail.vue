<template>
  <div v-if="detail" class="detail">
    <!-- 面包屑 -->
    <div class="crumb">
      <span @click="$router.push('/')">首页</span>
      <span class="sep">›</span>
      <span>{{ detail.product.categoryName || '商品' }}</span>
      <span class="sep">›</span>
      <span class="cur">{{ detail.product.pname }}</span>
    </div>

    <div class="main">
      <!-- 左侧大图 -->
      <div class="pic-wrap">
        <img :src="productImgUrl(detail.product)" class="pic" alt="商品图" />
      </div>

      <!-- 右侧信息 -->
      <div class="info">
        <h1 class="name">{{ detail.product.pname }}</h1>
        <p v-if="detail.product.subName" class="sub">{{ detail.product.subName }}</p>

        <!-- 价格区 -->
        <div class="price-box">
          <div class="price-row">
            <span class="cur">
              <template v-if="currentSku">¥{{ currentSku.price }}</template>
              <template v-else-if="priceRange">¥{{ priceRange.min }} ~ ¥{{ priceRange.max }}</template>
              <template v-else>¥{{ detail.product.price }}</template>
            </span>
            <span v-if="currentSku" class="stock">库存 {{ currentSku.stock }} 件</span>
            <span v-else-if="missing.length" class="stock">请选择规格</span>
          </div>
          <div class="stats">
            <span>评分 <b>⭐ {{ detail.product.rating || 5.0 }}</b></span>
            <span>已售 <b>{{ detail.product.sales || 0 }}</b> 件</span>
            <span v-if="detail.product.brandName">品牌 <b>{{ detail.product.brandName }}</b></span>
          </div>
        </div>

        <!-- 服务保障 -->
        <div class="promise">
          <span>✔ 正品保障</span>
          <span>✔ 七天无理由退换</span>
          <span>✔ 极速发货</span>
        </div>

        <!-- 规格选择（京东式分组：选颜色 → 选内存，无效组合置灰） -->
        <div v-if="detail.skus.length" class="skus">
          <p class="sku-title">选择规格</p>
          <sku-selector
            :skus="detail.skus"
            :auto-select="true"
            @change="onSkuChange"
          />
          <p v-if="!currentSku && missing.length" class="sku-tip">请选择：{{ missing.join(' / ') }}</p>
        </div>

        <!-- 数量 -->
        <div v-if="currentSku" class="qty-row">
          <span class="qty-name">数量</span>
          <div class="count">
            <button class="cbtn" @click="changeCnt(-1)">−</button>
            <span class="num">{{ cnt }}</span>
            <button class="cbtn" @click="changeCnt(1)">＋</button>
          </div>
          <span class="qty-stock">库存 {{ currentSku.stock }} 件</span>
        </div>

        <!-- 操作 -->
        <div class="actions">
          <button class="btn cart-btn" @click="addToCart(false)">加入购物车</button>
          <button class="btn buy-btn" @click="addToCart(true)">立即购买</button>
        </div>
      </div>
    </div>

    <!-- 详情 tab -->
    <div class="card">
      <div class="tabs">
        <span class="tab" :class="{ on: tab === 1 }" @click="tab = 1">商品介绍</span>
        <span class="tab" :class="{ on: tab === 2 }" @click="tab = 2">规格参数</span>
        <span class="tab" :class="{ on: tab === 3 }" @click="tab = 3">售后保障</span>
      </div>
      <div v-if="tab === 1" class="panel">
        <p class="desc">{{ detail.product.detail || '暂无详情' }}</p>
      </div>
      <div v-else-if="tab === 2" class="panel">
        <table class="spec">
          <tr><td>商品名称</td><td>{{ detail.product.pname }}</td></tr>
          <tr><td>品牌</td><td>{{ detail.product.brandName || '平台' }}</td></tr>
          <tr><td>类目</td><td>{{ detail.product.categoryName }}</td></tr>
          <tr><td>销量</td><td>{{ detail.product.sales || 0 }} 件</td></tr>
          <tr><td>评分</td><td>{{ detail.product.rating || 5.0 }}</td></tr>
        </table>
      </div>
      <div v-else class="panel">
        <p class="desc">本商品支持七天无理由退换，正品保障，由平台自营发货，全国极速送达。</p>
      </div>
    </div>

    <!-- 猜你喜欢：基于当前商品的语义向量做相似召回，无结果时组件自身不渲染 -->
    <RecommendList :pid="$route.params.pid" />

    <!-- 加入购物车成功提示 -->
    <transition name="fade">
      <div v-if="toast" class="toast">{{ toast }}</div>
    </transition>
  </div>

  <div v-else class="empty">{{ error || '商品加载中…' }}</div>
</template>

<script>
import store from '../store'
import SkuSelector from '../components/SkuSelector.vue'
import RecommendList from '../components/RecommendList.vue'
import { productHttp, errMsg } from '../utils/request'
import { productImgUrl } from '../utils/config'

// 访客唯一标识：存在 localStorage，用于后端 UV 去重统计
function clientId () {
  let id = localStorage.getItem('ecommerce_client_id')
  if (!id) {
    id = 'v-' + Date.now().toString(36) + '-' + Math.random().toString(36).slice(2, 10)
    localStorage.setItem('ecommerce_client_id', id)
  }
  return id
}

export default {
  name: 'ProductDetail',
  components: { SkuSelector, RecommendList },
  data () {
    return {
      store,
      detail: null,
      currentSku: null,
      missing: [],
      priceRange: null,
      cnt: 1,
      error: '',
      toast: '',
      toastTimer: null,
      tab: 1
    }
  },
  watch: {
    // 商品详情页之间互相跳转（如点「猜你喜欢」里的商品）时，路由参数变了但组件被复用，
    // created 不会再执行一次，必须靠这个 watcher 重新拉数据并把上一次的选中状态清干净。
    '$route.params.pid' () {
      this.reset()
      this.load()
    }
  },
  created () {
    this.load()
  },
  methods: {
    productImgUrl,
    // 切换商品时清掉上一个商品留下的状态，避免闪出错价的旧 SKU
    reset () {
      this.detail = null
      this.currentSku = null
      this.missing = []
      this.priceRange = null
      this.cnt = 1
      this.error = ''
      this.tab = 1
    },
    async load () {
      try {
        const res = await productHttp.get(`/product/detail/${this.$route.params.pid}`, {
          params: { clientId: clientId() }
        })
        this.detail = res.data
        // 默认规格由 SkuSelector 的 autoSelect 逻辑决定（选第一个有货组合）
      } catch (e) {
        this.error = errMsg(e, '商品加载失败')
      }
    },
    onSkuChange ({ sku, missing, priceRange }) {
      this.currentSku = sku
      this.missing = missing || []
      this.priceRange = priceRange
      if (sku) this.cnt = 1
    },
    changeCnt (delta) {
      if (!this.currentSku) return
      const max = this.currentSku.stock || 1
      let next = this.cnt + delta
      if (next < 1) next = 1
      if (next > max) next = max
      this.cnt = next
    },
    showToast (msg) {
      this.toast = msg
      clearTimeout(this.toastTimer)
      this.toastTimer = setTimeout(() => { this.toast = '' }, 1600)
    },
    async addToCart (buyNow) {
      if (!this.currentSku) {
        const need = this.missing.length ? `请先选择：${this.missing.join(' / ')}` : '请先选择规格'
        this.showToast(need)
        return
      }
      if (!store.isLoggedIn) {
        if (window.confirm('登录后才能加入购物车，现在去登录？')) {
          this.$router.push({ path: '/login', query: { redirect: this.$route.fullPath } })
        }
        return
      }
      try {
        await productHttp.post('/car/add', null, { params: { psid: this.currentSku.psid, cnt: this.cnt } })
        this.showToast('已加入购物车')
        if (buyNow) {
          this.$router.push({
            path: '/checkout',
            query: { pid: this.detail.product.pid, psid: this.currentSku.psid, cnt: this.cnt }
          })
        }
      } catch (e) {
        alert(errMsg(e, '加入购物车失败'))
      }
    }
  }
}
</script>

<style scoped>
.crumb { font-size: 13px; color: #999; margin-bottom: 14px; display: flex; gap: 6px; align-items: center; }
.crumb span { cursor: pointer; }
.crumb span:hover { color: #1e6fff; }
.crumb .cur { color: #666; cursor: default; }
.crumb .sep { cursor: default; color: #ccc; }

.main {
  display: flex;
  gap: 26px;
  background: #fff;
  border-radius: 12px;
  box-shadow: 0 2px 10px rgba(30, 111, 255, 0.06);
  padding: 24px;
  margin-bottom: 18px;
}
.pic-wrap {
  width: 360px;
  height: 360px;
  flex-shrink: 0;
  border-radius: 10px;
  overflow: hidden;
  background: #f0f4fb;
}
.pic { width: 100%; height: 100%; object-fit: cover; }
.info { flex: 1; }

.name { font-size: 24px; font-weight: 700; margin-bottom: 6px; }
.sub { color: #666; font-size: 14px; margin-bottom: 16px; }

.price-box { background: linear-gradient(135deg, #fff7f7, #ffe9e9); border-radius: 8px; padding: 16px 20px; margin-bottom: 16px; }
.price-row { display: flex; align-items: baseline; gap: 14px; margin-bottom: 8px; }
.cur { font-size: 32px; font-weight: 800; color: #f5222d; }
.stock { font-size: 13px; color: #999; }
.stats { display: flex; gap: 22px; font-size: 13px; color: #888; }
.stats b { color: #333; }

.promise { display: flex; gap: 24px; font-size: 13px; color: #52a832; padding: 12px 0; border-top: 1px dashed #eee; border-bottom: 1px dashed #eee; margin-bottom: 18px; }

.skus { margin-bottom: 6px; }
.sku-title { font-size: 13px; color: #666; margin-bottom: 6px; }
.sku-tip { font-size: 13px; color: #f5222d; margin: 6px 0 0 66px; }

.qty-row {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 10px 0;
  border-top: 1px dashed #eee;
  margin-bottom: 18px;
}
.qty-name { font-size: 13px; color: #999; width: 52px; }
.count { display: inline-flex; align-items: center; border: 1px solid #d7e3f8; border-radius: 6px; overflow: hidden; }
.cbtn { width: 30px; height: 30px; background: #fafcff; border: none; cursor: pointer; font-size: 16px; color: #1e6fff; }
.cbtn:hover { background: #e8f0ff; }
.num { width: 44px; text-align: center; font-size: 14px; }
.qty-stock { font-size: 12px; color: #999; }

.actions { display: flex; gap: 14px; }
.cart-btn {
  background: linear-gradient(135deg, #ffa500, #ff8c00);
  color: #fff;
  font-size: 16px;
  padding: 11px 34px;
  border: none;
  border-radius: 6px;
  cursor: pointer;
  font-weight: 600;
  transition: filter 0.2s;
}
.cart-btn:hover { filter: brightness(1.05); }
.buy-btn {
  background: linear-gradient(135deg, #f5222d, #e01111);
  color: #fff;
  font-size: 16px;
  padding: 11px 34px;
  border: none;
  border-radius: 6px;
  cursor: pointer;
  font-weight: 600;
  transition: filter 0.2s;
}
.buy-btn:hover { filter: brightness(1.05); }

.card { background: #fff; border-radius: 12px; box-shadow: 0 2px 10px rgba(30, 111, 255, 0.06); padding: 20px 24px; }
.tabs { display: flex; gap: 4px; border-bottom: 2px solid #f0f2f5; margin-bottom: 18px; }
.tab { padding: 10px 22px; font-size: 15px; color: #666; cursor: pointer; border-bottom: 2px solid transparent; margin-bottom: -2px; }
.tab.on { color: #1e6fff; font-weight: 700; border-color: #1e6fff; }
.panel .desc { font-size: 14px; color: #555; line-height: 1.9; }
.spec { width: 100%; border-collapse: collapse; font-size: 14px; }
.spec td { padding: 10px 14px; border: 1px solid #f0f2f5; }
.spec td:first-child { width: 140px; color: #999; background: #fafbfd; }

.toast {
  position: fixed;
  left: 50%;
  bottom: 90px;
  transform: translateX(-50%);
  background: rgba(0, 0, 0, 0.78);
  color: #fff;
  font-size: 14px;
  padding: 11px 22px;
  border-radius: 24px;
  z-index: 999;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.2);
}
.fade-enter-active, .fade-leave-active { transition: opacity 0.25s; }
.fade-enter, .fade-leave-to { opacity: 0; }

.empty { text-align: center; color: #999; padding: 60px 0; }
</style>
