<template>
  <div id="app">
    <!-- 启动中：先跑一次 /refresh 把 access token 准备好，再渲染页面。
         否则刷新后子路由(如优惠券页)会比 refresh 更早发请求，导致带不上 token 被当成匿名用户 -->
    <div v-if="!booted" class="boot-splash">
      <div class="boot-logo">电商平台</div>
      <p class="boot-tip">加载中…</p>
    </div>

    <template v-else>
      <HeaderBar />
      <main class="page">
        <router-view />
      </main>

      <!-- 页脚 -->
      <footer class="footer">
        <div class="footer-inner">
          <div class="footer-links">
            <a @click="$router.push('/')">关于我们</a>
            <a @click="$router.push('/')">帮助中心</a>
            <a @click="$router.push('/')">售后保障</a>
            <a @click="$router.push('/')">商家入驻</a>
            <a @click="$router.push('/')">联系客服</a>
          </div>
          <p class="copyright">© 2026 电商平台 · 仅用于学习演示</p>
        </div>
      </footer>

      <!-- 右下角悬浮购物车入口 -->
      <button class="cart-float" title="购物车" @click="$router.push('/cart')">
        🛒
      </button>

      <!-- 右下角智能客服（悬浮在购物车按钮上方） -->
      <AiChatWidget />
    </template>
  </div>
</template>

<script>
import HeaderBar from './components/HeaderBar.vue'
import AiChatWidget from './components/AiChatWidget.vue'
import store from './store'
import http from './utils/request'

export default {
  name: 'App',
  components: { HeaderBar, AiChatWidget },
  data () {
    return { store, booted: false }
  },
  async mounted () {
    // 启动引导：先把 access token 换好（7天自动登录），再让页面内容渲染。
    // 加 3 秒兜底超时，防止 refresh 接口挂起导致一直停在"加载中"。
    const finish = () => { this.booted = true }
    const timer = setTimeout(finish, 3000)
    try {
      if (!store.accessToken) {
        // 7天自动登录：没有 access token 时用 refresh cookie 免密换新 token
        const res = await http.post('/refresh')
        if (res.data && res.data.accessToken) {
          store.setLogin(res.data.user, res.data.accessToken)
        }
      }
    } catch (e) {
      // 没有 cookie / 已过期 → 保持未登录状态
    } finally {
      clearTimeout(timer)
      this.booted = true
    }
  }
}
</script>

<style>
/* ---------- 全局样式 ---------- */
* { margin: 0; padding: 0; box-sizing: border-box; }
body {
  background: #eef3fb;
  font-family: "Segoe UI", "PingFang SC", "Microsoft YaHei", sans-serif;
  color: #333;
}

.page {
  max-width: 1400px;
  margin: 24px auto;
  padding: 0 16px;
}

/* ---------- 页脚 ---------- */
.footer {
  background: #fff;
  border-top: 1px solid #f0f2f5;
  margin-top: 40px;
}
.footer-inner {
  max-width: 1400px;
  margin: 0 auto;
  padding: 26px 16px;
  text-align: center;
}
.footer-links {
  display: flex;
  justify-content: center;
  gap: 28px;
  margin-bottom: 12px;
}
.footer-links a { font-size: 13px; color: #666; cursor: pointer; }
.footer-links a:hover { color: #1e6fff; }
.copyright { font-size: 12px; color: #999; }

/* 通用卡片 */
.card {
  background: #fff;
  border-radius: 10px;
  box-shadow: 0 2px 10px rgba(30, 111, 255, 0.08);
  padding: 24px;
  margin-bottom: 18px;
}
.card h2 {
  font-size: 18px;
  color: #1e6fff;
  margin-bottom: 18px;
  border-left: 4px solid #1e6fff;
  padding-left: 10px;
}

/* 通用按钮 */
.btn {
  padding: 9px 20px;
  border: none;
  border-radius: 6px;
  font-size: 14px;
  cursor: pointer;
  transition: all 0.2s;
  white-space: nowrap;
}
.btn.primary { background: #1e6fff; color: #fff; }
.btn.primary:hover { background: #0d55e0; }
.btn.ghost { background: #fff; color: #1e6fff; border: 1px solid #1e6fff; }
.btn.ghost:hover { background: #f0f6ff; }
.btn.danger { background: #fff; color: #f5222d; border: 1px solid #f5222d; }
.btn.danger:hover { background: #fff1f0; }
.btn:disabled { opacity: 0.6; cursor: not-allowed; }

/* 通用输入框 */
.input {
  width: 100%;
  padding: 9px 12px;
  border: 1px solid #d7e3f8;
  border-radius: 6px;
  font-size: 14px;
  outline: none;
  transition: border-color 0.2s, box-shadow 0.2s;
}
.input:focus { border-color: #1e6fff; box-shadow: 0 0 0 3px rgba(30, 111, 255, 0.15); }

.form-row { margin-bottom: 14px; }
.form-row label {
  display: block;
  font-size: 13px;
  color: #666;
  margin-bottom: 6px;
}

/* 右下角悬浮购物车按钮 */
.cart-float {
  position: fixed;
  right: 26px;
  bottom: 30px;
  width: 54px;
  height: 54px;
  border-radius: 50%;
  background: linear-gradient(135deg, #1e6fff, #4d9fff);
  border: none;
  color: #fff;
  font-size: 24px;
  line-height: 1;
  cursor: pointer;
  box-shadow: 0 4px 14px rgba(30, 111, 255, 0.4);
  z-index: 999;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: transform 0.2s, box-shadow 0.2s;
}
.cart-float:hover {
  transform: translateY(-2px) scale(1.04);
  box-shadow: 0 6px 20px rgba(30, 111, 255, 0.5);
}

/* 错误 / 成功提示 */
.tip-error { color: #f5222d; font-size: 13px; margin: 8px 0; }
.tip-success { color: #52c41a; font-size: 13px; margin: 8px 0; }

/* 启动引导屏（等待 /refresh 完成前的占位） */
.boot-splash {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 14px;
  background: #eef3fb;
}
.boot-logo {
  font-size: 34px;
  font-weight: 800;
  color: #fff;
  background: linear-gradient(135deg, #1e6fff, #4d9fff);
  padding: 10px 20px;
  border-radius: 10px;
  letter-spacing: 4px;
}
.boot-tip { font-size: 14px; color: #999; }
</style>
