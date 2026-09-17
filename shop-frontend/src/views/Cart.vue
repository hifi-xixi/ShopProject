<template>
  <div class="cart">
    <!-- 未登录引导 -->
    <div v-if="!store.isLoggedIn" class="empty">
      <p>登录后才能查看购物车</p>
      <button class="btn primary" @click="$router.push('/login')">去登录</button>
    </div>

    <template v-else>
      <h1 class="title">我的购物车 <span v-if="items.length">（{{ items.length }} 件）</span></h1>

      <p v-if="loading" class="empty">加载中…</p>
      <p v-else-if="!items.length" class="empty">
        购物车还是空的，去首页逛逛吧
        <br /><br />
        <button class="btn primary" @click="$router.push('/')">去逛逛</button>
      </p>

      <template v-else>
        <!-- 商品列表（JD 式自营分组） -->
        <div class="list">
          <div class="store-head">
            <span class="store-icon">🏪</span>
            <span class="store-name">平台自营</span>
          </div>

          <div v-for="it in items" :key="it.psid" class="row">
            <label class="check">
              <input type="checkbox" :checked="it.selected === 1" @change="toggle(it)" />
            </label>
            <img :src="productImgUrl(it)" class="pic" alt="商品图" @click="goProduct(it)" />
            <div class="info">
              <p class="name" @click="goProduct(it)">{{ it.productName }}</p>
              <p class="attrs" @click="openSpec(it)">{{ it.attrsText }}<span class="change">换规格</span></p>
              <p class="mobile-price">¥{{ it.price }}</p>
            </div>
            <div class="cell price">¥{{ it.price }}</div>
            <div class="cell">
              <div class="count">
                <button class="cbtn" @click="changeCnt(it, -1)">−</button>
                <span class="num">{{ it.cnt }}</span>
                <button class="cbtn" @click="changeCnt(it, 1)">＋</button>
              </div>
            </div>
            <div class="cell subtotal">¥{{ it.subtotal }}</div>
            <div class="cell">
              <a class="del" @click="remove(it)">删除</a>
            </div>
          </div>
        </div>

        <!-- 结算栏 -->
        <div class="bar">
          <label class="check all">
            <input type="checkbox" :checked="allSelected" @change="toggleAll" />
            全选
          </label>
          <div class="total">
            已选 <span class="n">{{ selectedCount }}</span> 件，合计：
            <span class="amount">¥{{ selectedTotal }}</span>
            <span class="slogan">（不含运费）</span>
          </div>
          <button class="btn checkout" :disabled="selectedCount === 0" @click="checkout">去结算</button>
        </div>
      </template>
    </template>

    <!-- 换规格弹层（京东式） -->
    <div v-if="specDialog.visible" class="mask" @click.self="closeSpec">
      <div class="spec-dialog">
        <div v-if="specDialog.product" class="spec-head">
          <img :src="productImgUrl(specDialog.product)" class="pic" alt="商品图" />
          <div class="head-info">
            <p class="name">{{ specDialog.product.pname }}</p>
            <p v-if="specDialog.sku" class="price">¥{{ specDialog.sku.price }}（库存 {{ specDialog.sku.stock }} 件）</p>
            <p v-else-if="specDialog.priceRange" class="price">¥{{ specDialog.priceRange.min }} ~ ¥{{ specDialog.priceRange.max }}</p>
            <p v-else class="price">请选择规格</p>
          </div>
        </div>
        <sku-selector
          :skus="specDialog.skus"
          :value="specDialog.oldPsid"
          @change="onSpecChange"
        />
        <div class="spec-actions">
          <button class="btn ghost" @click="closeSpec">取消</button>
          <button
            class="btn primary"
            :disabled="!specDialog.sku || specDialog.sku.psid === specDialog.oldPsid"
            @click="confirmSpec"
          >确定</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script>
import store from '../store'
import SkuSelector from '../components/SkuSelector.vue'
import { productHttp, errMsg } from '../utils/request'
import { productImgUrl } from '../utils/config'

export default {
  name: 'Cart',
  components: { SkuSelector },
  data () {
    return {
      store,
      items: [],
      loading: false,
      specDialog: {
        visible: false,
        product: null,
        skus: [],
        oldPsid: null,
        sku: null,
        priceRange: null
      }
    }
  },
  computed: {
    selectedItems () {
      return this.items.filter(it => it.selected === 1)
    },
    selectedCount () {
      return this.selectedItems.reduce((sum, it) => sum + it.cnt, 0)
    },
    selectedTotal () {
      return this.selectedItems.reduce((sum, it) => sum + Number(it.subtotal || 0), 0).toFixed(2)
    },
    allSelected () {
      return this.items.length > 0 && this.selectedItems.length === this.items.length
    }
  },
  created () {
    if (store.isLoggedIn) this.load()
  },
  methods: {
    productImgUrl,
    goProduct (it) {
      this.$router.push('/product/' + it.productId)
    },
    async load () {
      this.loading = true
      try {
        const res = await productHttp.get('/car/list')
        this.items = res.data || []
      } catch (e) {
        alert(errMsg(e, '购物车加载失败'))
      } finally {
        this.loading = false
      }
    },
    async changeCnt (it, delta) {
      const cnt = it.cnt + delta
      try {
        await productHttp.put('/car/update', null, { params: { id: it.psid, cnt } })
        await this.load()
      } catch (e) {
        alert(errMsg(e, '修改数量失败'))
      }
    },
    async toggle (it) {
      try {
        await productHttp.put('/car/update', null, { params: { id: it.psid, selected: it.selected === 1 ? 0 : 1 } })
        await this.load()
      } catch (e) {
        alert(errMsg(e, '操作失败'))
      }
    },
    async toggleAll () {
      const target = this.allSelected ? 0 : 1
      try {
        await Promise.all(this.items.map(it =>
          productHttp.put('/car/update', null, { params: { id: it.psid, selected: target } })
        ))
        await this.load()
      } catch (e) {
        alert(errMsg(e, '操作失败'))
      }
    },
    async remove (it) {
      try {
        await productHttp.delete(`/car/delete/${it.psid}`)
        await this.load()
      } catch (e) {
        alert(errMsg(e, '删除失败'))
      }
    },
    checkout () {
      this.$router.push({ path: '/checkout', query: { from: 'cart' } })
    },
    // ---------- 换规格 ----------
    async openSpec (it) {
      try {
        const res = await productHttp.get('/product/detail/' + it.productId)
        this.specDialog = {
          visible: true,
          product: res.data.product,
          skus: res.data.skus || [],
          oldPsid: it.psid,
          sku: null,
          priceRange: null
        }
      } catch (e) {
        alert(errMsg(e, '加载规格失败'))
      }
    },
    onSpecChange ({ sku, priceRange }) {
      this.specDialog.sku = sku
      this.specDialog.priceRange = priceRange
    },
    closeSpec () {
      this.specDialog.visible = false
    },
    async confirmSpec () {
      const d = this.specDialog
      if (!d.sku || d.sku.psid === d.oldPsid) return
      try {
        await productHttp.put('/car/spec', null, { params: { id: d.oldPsid, psid: d.sku.psid } })
        this.closeSpec()
        await this.load()
      } catch (e) {
        alert(errMsg(e, '换规格失败'))
      }
    }
  }
}
</script>

<style scoped>
.title { font-size: 22px; font-weight: 700; margin-bottom: 18px; color: #333; }
.title span { font-size: 14px; color: #999; font-weight: 400; }

.list { background: #fff; border-radius: 12px; box-shadow: 0 2px 10px rgba(30, 111, 255, 0.06); overflow: hidden; }
.store-head {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 12px 20px;
  background: #fafbfd;
  border-bottom: 1px solid #f0f2f5;
}
.store-icon { font-size: 16px; }
.store-name { font-size: 14px; font-weight: 600; color: #333; }

.row {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 16px 20px;
  border-bottom: 1px solid #f4f6f9;
}
.row:last-child { border-bottom: none; }
.check { display: flex; align-items: center; }
.check input { width: 17px; height: 17px; cursor: pointer; accent-color: #1e6fff; }
.pic {
  width: 80px;
  height: 80px;
  border-radius: 8px;
  object-fit: cover;
  background: #f0f4fb;
  cursor: pointer;
  flex-shrink: 0;
}
.info { flex: 1; min-width: 0; }
.name {
  font-size: 14px;
  color: #333;
  cursor: pointer;
  line-height: 1.4;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.name:hover { color: #1e6fff; }
.attrs { font-size: 12px; color: #999; margin-top: 6px; cursor: pointer; }
.attrs:hover { color: #1e6fff; }
.change { color: #1e6fff; margin-left: 6px; }
.mobile-price { display: none; }

.cell { width: 120px; text-align: center; flex-shrink: 0; }
.cell.price { color: #333; font-size: 14px; }
.cell.subtotal { color: #f5222d; font-weight: 700; font-size: 14px; }

.count { display: inline-flex; align-items: center; border: 1px solid #d7e3f8; border-radius: 6px; overflow: hidden; }
.cbtn { width: 30px; height: 30px; background: #fafcff; border: none; cursor: pointer; font-size: 16px; color: #1e6fff; }
.cbtn:hover { background: #e8f0ff; }
.num { width: 44px; text-align: center; font-size: 14px; }

.del { color: #999; font-size: 13px; cursor: pointer; }
.del:hover { color: #f5222d; }

.bar {
  display: flex;
  align-items: center;
  gap: 18px;
  background: #fff;
  border-radius: 12px;
  box-shadow: 0 2px 10px rgba(30, 111, 255, 0.06);
  padding: 14px 20px;
  margin-top: 16px;
  position: sticky;
  bottom: 12px;
}
.check.all { font-size: 14px; gap: 8px; }
.total { flex: 1; font-size: 14px; }
.n { color: #1e6fff; font-weight: 700; }
.amount { color: #f5222d; font-size: 22px; font-weight: 800; }
.slogan { font-size: 12px; color: #999; }
.checkout {
  background: linear-gradient(135deg, #f5222d, #e01111);
  color: #fff;
  padding: 11px 34px;
  font-size: 16px;
  font-weight: 600;
  border: none;
  border-radius: 6px;
  cursor: pointer;
  transition: filter 0.2s;
}
.checkout:hover:not(:disabled) { filter: brightness(1.05); }
.checkout:disabled { opacity: 0.5; cursor: not-allowed; }

.empty { text-align: center; color: #999; padding: 60px 0; font-size: 14px; }

/* ---------- 换规格弹层 ---------- */
.mask {
  position: fixed;
  inset: 0;
  background: rgba(0, 0, 0, 0.45);
  z-index: 1000;
  display: flex;
  align-items: center;
  justify-content: center;
}
.spec-dialog {
  width: 480px;
  max-width: 92vw;
  max-height: 82vh;
  overflow-y: auto;
  background: #fff;
  border-radius: 12px;
  padding: 20px 24px;
  box-shadow: 0 8px 30px rgba(0, 0, 0, 0.18);
}
.spec-head {
  display: flex;
  gap: 14px;
  align-items: center;
  padding-bottom: 14px;
  border-bottom: 1px solid #f4f6f9;
  margin-bottom: 12px;
}
.spec-head .pic {
  width: 64px;
  height: 64px;
  flex-shrink: 0;
}
.head-info { min-width: 0; }
.head-info .name {
  font-size: 14px;
  color: #333;
  margin-bottom: 6px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.head-info .price { font-size: 16px; color: #f5222d; font-weight: 700; }
.spec-actions {
  display: flex;
  justify-content: flex-end;
  gap: 12px;
  margin-top: 16px;
  padding-top: 14px;
  border-top: 1px solid #f4f6f9;
}
.spec-actions .btn { min-width: 88px; }

@media (max-width: 640px) {
  .cell.price, .cell.subtotal { display: none; }
  .mobile-price { display: block; color: #f5222d; font-weight: 700; margin-top: 6px; }
}
</style>
