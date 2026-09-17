<template>
  <div class="header">
    <!-- 认证页（登录/注册/忘记密码）：极简头部，不展示搜索框和分类导航 -->
    <div v-if="isAuthPage" class="auth-header">
      <div class="auth-inner">
        <div class="logo" @click="go('/')">电商平台</div>
        <a class="back" @click="go('/')">← 返回商城首页</a>
      </div>
    </div>

    <!-- 正常页面：完整头部 -->
    <template v-else>
    <!-- 顶部登录条 -->
    <div class="topbar">
      <div class="topbar-inner">
        <span class="slogan">电商平台 · 多快好省</span>
        <div class="topbar-right">
          <template v-if="store.isLoggedIn">
            <span class="hi">你好，<b class="uname">{{ store.user.uname }}</b></span>
            <span class="sep"></span>
            <a class="tlink" @click="go('/personal')">个人中心</a>
            <a class="tlink" @click="go('/orders')">我的订单</a>
            <a class="tlink" @click="go('/coupon')">优惠券中心</a>
            <a class="tlink" @click="go('/kill')">秒杀</a>
            <a class="tlink" @click="go('/address')">收货地址</a>
            <a class="tlink" @click="go('/publish')">发布商品</a>
            <a class="tlink cart" @click="go('/cart')">🛒 购物车</a>
            <a class="tlink logout" @click="logout">退出</a>
          </template>
          <template v-else>
            <a class="tlink login" @click="go('/login')">你好，请登录</a>
            <a class="tlink" @click="go('/register')">免费注册</a>
            <a class="tlink cart" @click="go('/cart')">🛒 购物车</a>
          </template>
        </div>
      </div>
    </div>

    <!-- 主栏：logo + 搜索 + 右侧欢迎 -->
    <div class="mainbar">
      <div class="mainbar-inner">
        <div class="logo" @click="go('/')">电商平台</div>
        <div class="search">
          <input
            v-model="keyword"
            class="search-input"
            placeholder="手机 / 耳机 / 键盘"
            @keyup.enter="search"
          />
          <button class="search-btn" @click="search">搜索</button>
        </div>
      </div>
      <div class="welcome">
        <template v-if="store.isLoggedIn">
          <img
            :src="store.user.photo ? photoUrl(store.user.photo) : defaultAvatar"
            class="w-avatar"
            alt="头像"
          />
          <span class="w-text">欢迎，<b>{{ store.user.uname }}</b></span>
        </template>
        <template v-else>
          <span class="w-text">欢迎光临电商平台</span>
        </template>
      </div>
    </div>

    </template>
  </div>
</template>

<script>
import store from '../store'
import http from '../utils/request'
import { photoUrl } from '../utils/config'

export default {
  name: 'HeaderBar',
  data () {
    return {
      store,
      keyword: ''
    }
  },
  computed: {
    // 认证页（登录/注册/忘记密码）：只显示极简头部，不展示搜索框
    isAuthPage () {
      return ['/login', '/register', '/forgot'].includes(this.$route.path)
    },
    // 默认头像（未设置头像时显示）
    defaultAvatar () {
      return "data:image/svg+xml;utf8,<svg xmlns='http://www.w3.org/2000/svg' width='30' height='30'><rect width='30' height='30' rx='15' fill='%23e8f0ff'/><text x='50%25' y='58%25' text-anchor='middle' font-size='16'>👤</text></svg>"
    }
  },
  methods: {
    photoUrl,
    go (path) {
      if (this.$route.fullPath === path) return
      this.$router.push(path)
    },
    search () {
      const kw = (this.keyword || '').trim()
      if (!kw) return
      this.$router.push({ path: '/', query: { kw } })
    },
    async logout () {
      try {
        await http.post('/logout')
      } catch (e) { /* 即使失败也清本地状态 */ }
      store.clear()
      if (this.$route.path !== '/') {
        this.$router.push('/')
      }
    }
  }
}
</script>

<style scoped>
.header { background: #fff; box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06); }

/* ---------- 认证页极简头 ---------- */
.auth-header { background: #fff; border-bottom: 1px solid #f0f2f5; }
.auth-inner {
  max-width: 1400px;
  margin: 0 auto;
  padding: 14px 16px;
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.auth-inner .logo { position: static; transform: none; margin: 0; }
.back { font-size: 14px; color: #666; cursor: pointer; }
.back:hover { color: #1e6fff; }

/* ---------- 顶部登录条 ---------- */
.topbar { background: #f7f9fc; border-bottom: 1px solid #f0f2f5; font-size: 12px; color: #666; }
.topbar-inner {
  max-width: 1400px;
  margin: 0 auto;
  height: 32px;
  padding: 0 16px;
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.slogan { color: #999; }
.topbar-right { display: flex; align-items: center; gap: 10px; }
.hi b { color: #1e6fff; }
.tlink { cursor: pointer; color: #666; }
.tlink:hover { color: #1e6fff; }
.tlink.login { color: #1e6fff; font-weight: 600; }
.tlink.logout:hover { color: #f5222d; }
.sep { width: 1px; height: 12px; background: #e0e3e8; }

/* ---------- 主栏 ---------- */
.mainbar {
  max-width: 1400px;
  margin: 0 auto;
  padding: 16px;
  display: flex;
  align-items: center;
  justify-content: center;
  position: relative;
}
.logo {
  position: absolute;
  left: 16px;
  top: 50%;
  transform: translateY(-50%);
  font-size: 30px;
  font-weight: 800;
  color: #fff;
  background: linear-gradient(135deg, #1e6fff, #4d9fff);
  padding: 8px 16px;
  border-radius: 8px;
  cursor: pointer;
  letter-spacing: 2px;
  user-select: none;
}
.search {
  width: 100%;
  max-width: 560px;
  display: flex;
  border: 2px solid #1e6fff;
  border-radius: 6px;
  overflow: hidden;
  background: #fff;
}
.search-input {
  flex: 1;
  border: none;
  outline: none;
  padding: 11px 14px;
  font-size: 14px;
  color: #333;
}
.search-btn {
  background: #1e6fff;
  color: #fff;
  border: none;
  padding: 0 26px;
  font-size: 15px;
  cursor: pointer;
  transition: background 0.2s;
}
.search-btn:hover { background: #0d55e0; }

/* 主栏右侧：欢迎 + 头像 */
.welcome {
  position: absolute;
  right: 16px;
  top: 50%;
  transform: translateY(-50%);
  display: flex;
  align-items: center;
  gap: 8px;
}
.w-avatar {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  object-fit: cover;
  border: 1px solid #e0e6ef;
}
.w-text { font-size: 14px; color: #666; }
.w-text b { color: #1e6fff; }

</style>
