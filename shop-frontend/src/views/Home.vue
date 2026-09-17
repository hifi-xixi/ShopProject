<template>
  <div class="home">
    <!-- 首屏三栏：左侧类目 + 中间轮播 + 右侧信息卡 -->
    <div class="hero">
      <aside class="cat-panel">
        <div
          v-for="c in categories"
          :key="c.cid"
          class="cat-item"
          @click="goCat(c)"
        >
          <span class="cat-name">{{ c.cname }}</span>
          <span class="arrow">›</span>
          <div v-if="c.children && c.children.length" class="cat-flyout" @click.stop>
            <a v-for="ch in c.children" :key="ch.cid" class="fly-item" @click="goCat(ch)">
              {{ ch.cname }}
            </a>
          </div>
        </div>
      </aside>

      <div class="banner" @mouseenter="stopBanner" @mouseleave="startBanner">
        <!-- 单个 slide + :key 切换：v-for+v-show 包在 transition 里是无效写法（Vue 警告且不换图），
             改成单元素 out-in 淡入淡出，bannerIndex 变化时才会真正换图 -->
        <transition name="fade" mode="out-in">
          <div
            :key="bannerIndex"
            class="slide"
            :style="{ background: banners[bannerIndex].bg }"
          >
            <div class="slide-text">
              <h1 v-if="banners[bannerIndex].title">{{ banners[bannerIndex].title }}</h1>
              <p v-if="banners[bannerIndex].sub">{{ banners[bannerIndex].sub }}</p>
              <button v-if="banners[bannerIndex].btn" class="slide-btn" @click="slideAction()">{{ banners[bannerIndex].btn }}</button>
            </div>
          </div>
        </transition>
        <div class="dots">
          <span
            v-for="(b, i) in banners"
            :key="i"
            class="dot"
            :class="{ on: i === bannerIndex }"
            @click="bannerIndex = i"
          ></span>
        </div>
      </div>

      <!-- 右侧信息栏 -->
      <aside class="side">
        <!-- 用户卡 -->
        <div class="side-card user-card">
          <template v-if="store.isLoggedIn">
            <p class="hi">你好，<b>{{ store.user.uname }}</b></p>
            <div class="quick-links">
              <a @click="go('/personal')">个人中心</a>
              <a @click="go('/coupon?tab=mine')">我的优惠券</a>
              <a @click="go('/address')">收货地址</a>
            </div>
          </template>
          <template v-else>
            <p class="hi">你好，欢迎光临电商平台</p>
            <div class="auth-btns">
              <button class="abtn primary" @click="go('/login')">登录</button>
              <button class="abtn" @click="go('/register')">注册</button>
            </div>
          </template>
        </div>

        <!-- 平台公告 -->
        <div class="side-card notice-card">
          <p class="nc-title">平台公告</p>
          <ul class="nc-list">
            <li>· 新人注册即领专属优惠券</li>
            <li>· 连续登录 7 天领登录奖励券</li>
            <li>· 全场自营，正品保障，极速发货</li>
          </ul>
        </div>
      </aside>
    </div>

    <!-- 热卖推荐 -->
    <section class="goods">
      <div class="goods-head">
        <h2 class="section-title">{{ filtering ? '相关商品' : '热卖推荐' }}</h2>
        <div v-if="filtering" class="filter-info">
          <span v-if="currentCatName" class="fb-tag">分类：{{ currentCatName }}</span>
          <span v-if="keyword" class="fb-tag">搜索：{{ keyword }}</span>
          <a class="fb-clear" @click="clearFilter">清除筛选 ✕</a>
        </div>
      </div>
      <p v-if="loading" class="empty">商品加载中…</p>
      <p v-else-if="!goods.length" class="empty">没有找到相关商品</p>
      <div v-else class="goods-grid">
        <div v-for="g in goods" :key="g.pid" class="goods-card" @click="goDetail(g.pid)">
          <div class="pic-wrap">
            <img class="goods-pic" :src="productImgUrl(g)" :alt="g.pname" />
            <span class="tag">自营</span>
          </div>
          <!-- ES 搜索返回的 highLightPname 含 <em> 高亮标签；没有高亮（DB 降级）时回退原文 -->
          <p class="goods-name" v-html="g.highlightPname || g.pname"></p>
          <div class="price-row">
            <span class="price">¥<b>{{ g.price }}</b></span>
            <span class="meta">已售 {{ g.sales || 0 }}</span>
          </div>
          <div class="meta-row">
            <span class="rating">⭐ {{ g.rating || 5.0 }}</span>
            <span class="cat">{{ g.categoryName }}</span>
          </div>
        </div>
      </div>
    </section>
  </div>
</template>

<script>
import store from '../store'
import { productHttp } from '../utils/request'
import { productImgUrl } from '../utils/config'

export default {
  name: 'Home',
  data () {
    return {
      store,
      categories: [],
      goods: [],
      loading: false,
      // 筛选状态
      currentCat: 0,
      currentCatName: '',
      keyword: '',
      // 轮播
      bannerIndex: 0,
      bannerTimer: null,
      // 轮播图背景：图片放在 public/banners/ 下，加一层暗色渐变遮罩保证文字可读。
      // 想换图：把同尺寸的 jpg 覆盖到 public/banners/banner-1~3.jpg 即可，不用改代码。
      // 第一张保留"去逛逛"按钮，其余只放标题/副标题文案；不含"去注册/去登录"引导
      banners: [
        { bg: 'linear-gradient(rgba(10,20,40,0.45), rgba(10,20,40,0.45)), url(/banners/banner-1.jpg) center/cover no-repeat', title: '品质生活节', sub: '全场好物 · 满减优惠进行中', btn: '去逛逛' },
        { bg: 'linear-gradient(rgba(10,20,40,0.45), rgba(10,20,40,0.45)), url(/banners/banner-2.jpg) center/cover no-repeat', title: '购物有礼', sub: '下单即享惊喜好礼' },
        { bg: 'linear-gradient(rgba(10,20,40,0.45), rgba(10,20,40,0.45)), url(/banners/banner-3.jpg) center/cover no-repeat', title: '焕新季', sub: '潮流单品 · 随心挑选' }
      ]
    }
  },
  computed: {
    filtering () {
      return this.currentCat > 0 || !!this.keyword
    }
  },
  created () {
    this.applyQuery()
    this.loadCategories()
    this.loadGoods()
  },
  mounted () {
    this.startBanner()
  },
  beforeDestroy () {
    this.stopBanner()
  },
  watch: {
    '$route.query' () {
      this.applyQuery()
      this.loadGoods()
    }
  },
  methods: {
    productImgUrl,
    go (path) {
      if (this.$route.fullPath === path) return
      this.$router.push(path)
    },
    slideAction (action) {
      if (action === 'register') this.$router.push('/register')
      else if (action === 'login') this.$router.push('/login')
      else this.$router.push('/')
    },
    startBanner () {
      if (this.bannerTimer) return
      this.bannerTimer = setInterval(() => {
        this.bannerIndex = (this.bannerIndex + 1) % this.banners.length
      }, 4000)
    },
    stopBanner () {
      clearInterval(this.bannerTimer)
      this.bannerTimer = null
    },
    applyQuery () {
      const q = this.$route.query || {}
      this.currentCat = q.cat ? Number(q.cat) : 0
      this.keyword = q.kw || ''
      const all = []
      this.categories.forEach(c => {
        all.push(c)
        if (c.children) all.push(...c.children)
      })
      const hit = all.find(c => c.cid === this.currentCat)
      this.currentCatName = hit ? hit.cname : ''
    },
    async loadCategories () {
      try {
        const res = await productHttp.get('/category/tree')
        this.categories = (res.data || []).filter(c => c.clevel === 1)
      } catch (e) {
        this.categories = []
      }
    },
    goCat (c) {
      this.$router.push({ path: '/', query: { cat: c.cid } })
    },
    clearFilter () {
      this.$router.replace({ path: '/' })
    },
    goDetail (pid) {
      this.$router.push('/product/' + pid)
    },
    async loadGoods () {
      this.loading = true
      const params = { page: 1, size: 12 }
      if (this.currentCat > 0) params.categoryId = this.currentCat
      if (this.keyword) {
        // 关键词搜索走 ES 全文搜索接口（返回命中高亮字段），ES 不可用时后端自动降级 DB
        params.keyword = this.keyword
        try {
          const res = await productHttp.get('/product/search', { params })
          this.goods = (res.data && res.data.records) || []
        } catch (e) {
          this.goods = []
        } finally {
          this.loading = false
        }
        return
      }
      try {
        const res = await productHttp.get('/product/page', { params })
        this.goods = (res.data && res.data.records) || []
      } catch (e) {
        this.goods = []
      } finally {
        this.loading = false
      }
    }
  }
}
</script>

<style scoped>
/* ---------- 首屏三栏 ---------- */
.hero {
  display: flex;
  gap: 14px;
  margin-bottom: 20px;
  height: 300px;
}
.cat-panel {
  width: 220px;
  flex-shrink: 0;
  background: #fff;
  border-radius: 10px;
  box-shadow: 0 2px 10px rgba(30, 111, 255, 0.06);
  padding: 6px 0;
}
.cat-item {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 11px 16px;
  font-size: 14px;
  color: #333;
  cursor: pointer;
  transition: background 0.15s;
}
.cat-item:hover { background: #f0f6ff; color: #1e6fff; }
.cat-item .arrow { color: #ccc; font-size: 16px; }
.cat-flyout {
  display: none;
  position: absolute;
  left: 100%;
  top: 0;
  min-width: 150px;
  background: #fff;
  border-radius: 8px;
  box-shadow: 0 8px 24px rgba(0, 0, 0, 0.12);
  padding: 8px 0;
  flex-direction: column;
  overflow: visible;
  z-index: 20;
}
.cat-item:hover .cat-flyout { display: flex; }
.fly-item {
  font-size: 13px;
  color: #666;
  cursor: pointer;
  padding: 7px 14px;
  white-space: nowrap;
}
.fly-item:hover { color: #1e6fff; background: #f0f6ff; }

.banner {
  position: relative;
  flex: 1;
  border-radius: 10px;
  overflow: hidden;
  box-shadow: 0 2px 10px rgba(30, 111, 255, 0.06);
}
.slide {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  padding: 0 48px;
  color: #fff;
}
.slide-text h1 { font-size: 32px; margin-bottom: 10px; }
.slide-text p { font-size: 15px; opacity: 0.92; margin-bottom: 20px; }
.slide-btn {
  background: #fff;
  color: #333;
  border: none;
  padding: 9px 26px;
  font-size: 15px;
  font-weight: 600;
  border-radius: 22px;
  cursor: pointer;
  transition: opacity 0.2s;
}
.slide-btn:hover { opacity: 0.85; }
.dots {
  position: absolute;
  bottom: 14px;
  left: 50%;
  transform: translateX(-50%);
  display: flex;
  gap: 8px;
}
.dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.5);
  cursor: pointer;
}
.dot.on { background: #fff; width: 22px; border-radius: 5px; }
.fade-enter-active, .fade-leave-active { transition: opacity 0.4s; }
.fade-enter, .fade-leave-to { opacity: 0; }

/* ---------- 右侧信息栏 ---------- */
.side {
  width: 270px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.side-card {
  background: #fff;
  border-radius: 10px;
  box-shadow: 0 2px 10px rgba(30, 111, 255, 0.06);
  padding: 12px 14px;
}
.user-card .hi { font-size: 15px; color: #333; margin-bottom: 8px; }
.user-card .hi b { color: #1e6fff; }
.quick-links { display: flex; gap: 12px; }
.quick-links a { font-size: 13px; color: #666; cursor: pointer; }
.quick-links a:hover { color: #1e6fff; }
.auth-btns { display: flex; gap: 8px; }
.abtn {
  flex: 1;
  padding: 7px 0;
  border: 1px solid #1e6fff;
  border-radius: 6px;
  background: #fff;
  color: #1e6fff;
  font-size: 14px;
  cursor: pointer;
  transition: all 0.2s;
}
.abtn.primary { background: #1e6fff; color: #fff; }
.abtn:hover { opacity: 0.88; }

.notice-card { flex: 1; overflow: hidden; min-height: 0; }
.nc-title { font-size: 13px; font-weight: 600; color: #333; margin-bottom: 8px; }
.nc-list { list-style: none; }
.nc-list li { font-size: 12px; color: #888; margin-bottom: 6px; }

/* ---------- 商品区头部 ---------- */
.goods-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}
.filter-info { display: flex; align-items: center; gap: 10px; font-size: 13px; }
.fb-tag { background: #f0f6ff; color: #1e6fff; padding: 4px 10px; border-radius: 4px; }
.fb-clear { color: #999; cursor: pointer; }
.fb-clear:hover { color: #f5222d; }

/* ---------- 商品 ---------- */
.section-title { font-size: 20px; color: #1e6fff; font-weight: 700; margin: 0; }
.goods-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(190px, 1fr));
  gap: 16px;
}
.goods-card {
  background: #fff;
  border-radius: 10px;
  padding: 14px;
  box-shadow: 0 2px 10px rgba(30, 111, 255, 0.06);
  transition: transform 0.2s, box-shadow 0.2s;
  cursor: pointer;
  border: 1px solid #f2f6fc;
}
.goods-card:hover { transform: translateY(-3px); box-shadow: 0 6px 18px rgba(30, 111, 255, 0.12); }
.pic-wrap { position: relative; }
.goods-pic {
  width: 100%;
  height: 150px;
  object-fit: cover;
  border-radius: 8px;
  background: #f0f4fb;
  display: block;
}
.tag {
  position: absolute;
  top: 8px;
  left: 8px;
  background: #f5222d;
  color: #fff;
  font-size: 11px;
  padding: 2px 8px;
  border-radius: 3px;
}
.goods-name {
  font-size: 14px;
  color: #333;
  margin: 10px 0 8px;
  line-height: 1.4;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  min-height: 39px;
}
/* ES 搜索结果里 <em> 高亮命中词标红（v-html 渲染，scoped 下用 >>> 穿透） */
.goods-name >>> em { color: #f5222d; font-style: normal; }
.price-row { display: flex; align-items: baseline; justify-content: space-between; margin-bottom: 6px; }
.price { color: #f5222d; font-size: 13px; }
.price b { font-size: 19px; }
.meta { font-size: 12px; color: #999; }
.meta-row { display: flex; justify-content: space-between; font-size: 12px; color: #bbb; }
.rating { color: #faad14; }
.cat { color: #bbb; }
.empty { text-align: center; color: #999; padding: 50px 0; font-size: 14px; }
</style>
