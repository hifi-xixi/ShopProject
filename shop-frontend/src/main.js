import Vue from 'vue'
import App from './App.vue'
import router from './router'

import ElementUI from 'element-ui'
import 'element-ui/lib/theme-chalk/index.css'

Vue.use(ElementUI)

Vue.config.productionTip = false

// 图片加载失败兜底：任何 <img> 外链打不开（如测试数据的 dummyimage / 七牛 key 404）时，
// 统一换成本地占位图，避免页面出现破图标。只在加载失败时才生效，不影响正常图片。
document.addEventListener('error', function (e) {
  const target = e.target
  if (target && target.tagName === 'IMG' && !target.getAttribute('data-img-fb')) {
    target.setAttribute('data-img-fb', '1')
    target.src = '/img-placeholder.svg'
  }
}, true)

new Vue({
  router,
  render: h => h(App),
}).$mount('#app')
