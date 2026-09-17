<template>
  <!-- 数据为空 / 接口失败时整块不渲染：推荐是锦上添花，不能给详情页添乱 -->
  <div v-if="items.length" class="card">
    <h2>猜你喜欢</h2>
    <div class="rec-grid">
      <div v-for="p in items" :key="p.pid" class="rec-item" @click="open(p)">
        <div class="rec-pic">
          <img :src="productImgUrl(p)" :alt="p.pname" />
        </div>
        <div class="rec-name" :title="p.pname">{{ p.pname }}</div>
        <div class="rec-sub" :title="p.subName">{{ p.subName || '&nbsp;' }}</div>
        <div class="rec-price">
          <span class="yuan">¥</span>{{ p.price }}
        </div>
      </div>
    </div>
  </div>
</template>

<script>
import { productHttp } from '../utils/request'
import { productImgUrl } from '../utils/config'

/**
 * 「猜你喜欢」推荐位
 *
 * 走商品服务的 /product/ai/recommend/{pid}：后端用商品语义向量做 kNN 相似召回，
 * 所以推荐结果是「语义相近」而不是「同类目最新」。
 */
export default {
  name: 'RecommendList',
  props: {
    /** 当前商品 id，以它为基准找相似商品 */
    pid: { type: [String, Number], required: true },
    /** 展示条数 */
    size: { type: Number, default: 6 }
  },
  data () {
    return { items: [] }
  },
  watch: {
    // 从一个商品跳到另一个商品时，推荐列表要跟着换
    pid: 'load'
  },
  created () {
    this.load()
  },
  methods: {
    productImgUrl,
    async load () {
      if (!this.pid) return
      try {
        const res = await productHttp.get(`/product/ai/recommend/${this.pid}`, {
          params: { size: this.size }
        })
        this.items = res.data || []
      } catch (e) {
        // 向量模型没就绪 / ES 不可用都可能失败；推荐位静默隐藏即可，不打扰用户
        this.items = []
      }
    },
    open (p) {
      if (String(p.pid) === String(this.pid)) return
      this.$router.push(`/product/${p.pid}`)
    }
  }
}
</script>

<style scoped>
.rec-grid {
  display: grid;
  grid-template-columns: repeat(6, 1fr);
  gap: 14px;
}
.rec-item {
  background: #fff;
  border: 1px solid #f0f2f5;
  border-radius: 8px;
  padding: 10px;
  cursor: pointer;
  transition: all 0.2s;
}
.rec-item:hover {
  border-color: #1e6fff;
  box-shadow: 0 4px 14px rgba(30, 111, 255, 0.14);
  transform: translateY(-2px);
}
.rec-pic {
  width: 100%;
  height: 130px;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  background: #fafbfd;
  border-radius: 6px;
  margin-bottom: 8px;
}
.rec-pic img {
  max-width: 100%;
  max-height: 100%;
  object-fit: contain;
}
.rec-name {
  font-size: 13px;
  color: #333;
  line-height: 1.4;
  height: 36px;
  overflow: hidden;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}
.rec-sub {
  font-size: 12px;
  color: #999;
  height: 17px;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
  margin: 4px 0 6px;
}
.rec-price {
  color: #f5222d;
  font-size: 17px;
  font-weight: 700;
}
.rec-price .yuan { font-size: 12px; margin-right: 1px; }

@media (max-width: 1100px) {
  .rec-grid { grid-template-columns: repeat(3, 1fr); }
}
</style>
