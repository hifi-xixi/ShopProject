import Vue from 'vue'
import VueRouter from 'vue-router'
import store from '../store'

import Home from '../views/Home.vue'
import Login from '../views/Login.vue'
import Register from '../views/Register.vue'
import ForgotPassword from '../views/ForgotPassword.vue'
import PersonalCenter from '../views/PersonalCenter.vue'
import ChangePassword from '../views/ChangePassword.vue'
import Address from '../views/Address.vue'
import Coupon from '../views/Coupon.vue'
import ProductDetail from '../views/ProductDetail.vue'
import Cart from '../views/Cart.vue'
import Checkout from '../views/Checkout.vue'
import PayResult from '../views/PayResult.vue'
import MyOrders from '../views/MyOrders.vue'
import Kill from '../views/Kill.vue'
import ProductPublish from '../views/ProductPublish.vue'

Vue.use(VueRouter)

const routes = [
  { path: '/', name: 'home', component: Home },
  { path: '/login', name: 'login', component: Login },
  { path: '/register', name: 'register', component: Register },
  { path: '/forgot', name: 'forgot', component: ForgotPassword },
  { path: '/personal', name: 'personal', component: PersonalCenter, meta: { auth: true } },
  { path: '/password', name: 'password', component: ChangePassword, meta: { auth: true } },
  { path: '/address', name: 'address', component: Address, meta: { auth: true } },
  { path: '/coupon', name: 'coupon', component: Coupon },
  { path: '/product/:pid', name: 'product', component: ProductDetail },
  { path: '/cart', name: 'cart', component: Cart, meta: { auth: true } },
  { path: '/checkout', name: 'checkout', component: Checkout, meta: { auth: true } },
  { path: '/payResult', name: 'payResult', component: PayResult, meta: { auth: true } },
  { path: '/orders', name: 'orders', component: MyOrders, meta: { auth: true } },
  { path: '/kill', name: 'kill', component: Kill },
  // 发布商品：带 ?pid=xxx 时进入编辑模式，不带就是新增
  { path: '/publish', name: 'publish', component: ProductPublish, meta: { auth: true } }
]

const router = new VueRouter({
  mode: 'hash',
  routes
})

// 全局前置守卫：需要登录的页面，未登录先跳到登录页，登录后回到原页面
router.beforeEach((to, from, next) => {
  if (to.meta.auth && !store.isLoggedIn) {
    next({ path: '/login', query: { redirect: to.fullPath } })
  } else {
    next()
  }
})

export default router
