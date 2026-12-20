const { defineConfig } = require('@vue/cli-service')
module.exports = defineConfig({
  transpileDependencies: true,
  pages: {
    index: {
      entry: 'src/main.js',
      template: 'public/index.html',
      filename: 'index.html',
      title: '电商平台'
    }
  },
  devServer: {
    port: 8888,
    allowedHosts: 'all'
  }
})
