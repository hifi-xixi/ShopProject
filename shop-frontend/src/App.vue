<template>
  <div id="app">
    <button @click="test">网关测试</button>
    <p>返回：{{ result }}</p>
  </div>
</template>

<script>
import axios from 'axios'

export default {
  data() {
    return {
      result: ''
    }
  },
  methods: {
    async test() {
      const res = await axios.get('http://localhost/api/shop/user/test')
      this.result = res.data
    }
  }
}
</script>
