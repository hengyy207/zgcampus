import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// 浏览器直接打开/刷新页面路由（如 /post/3、/admin）时交给前端路由处理，
// 不转发给后端接口——否则页面路由会和 /post、/admin 等接口前缀撞车，
// 刷新详情页会直接显示后端 JSON
function spaFallback(req) {
  if ((req.headers.accept || '').includes('text/html')) {
    return '/index.html'
  }
}

// 后端接口代理配置（页面导航走前端路由，接口请求转发到 Spring Boot）
const apiProxy = {
  target: 'http://localhost:8080',
  changeOrigin: true,
  bypass: spaFallback
}

// Vite 配置：开发代理转发到 Spring Boot 后端
export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5173,
    proxy: {
      '/user': apiProxy,
      '/post': apiProxy,
      '/comment': apiProxy,
      '/like': apiProxy,
      '/category': apiProxy,
      '/admin': apiProxy,
      // 上传的图片由后端静态资源提供，开发环境也要代理，否则页面上的图片是 404
      '/file': apiProxy,
      '/uploads': apiProxy
    }
  }
})
