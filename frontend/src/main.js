import { createApp } from 'vue'
import 'element-plus/theme-chalk/dark/css-vars.css'
// 命令式 API 不在组件模板里，按需插件扫描不到样式，这里显式引入
import 'element-plus/theme-chalk/el-message.css'
import 'element-plus/theme-chalk/el-message-box.css'
import 'element-plus/theme-chalk/el-notification.css'
import App from './App.vue'
import router from './router'
import store from './store'
import { registerIcons } from './plugins/icons'
import { loadBackendCatalog } from './utils/model-catalog'
import './styles/index.scss'

async function bootstrap() {
  // Mock 只在开发环境加载：生产包绝不能带上演示数据与演示管理员口令。
  // 开发环境需要连真实后端时设置 VITE_MOCK=false 关闭。
  if (import.meta.env.DEV && import.meta.env.VITE_MOCK !== 'false') {
    await import('./mock')
  }
  const app = createApp(App)
  // 组件渲染/生命周期异常不应只停留在控制台，至少统一记录，便于接入监控平台
  app.config.errorHandler = (error, instance, info) => {
    console.error('[Vue error]', info, error)
  }
  // 只注册源码中实际用到的图标（含动态 :is 场景）
  registerIcons(app)
  app.use(store)
  app.use(router)
  app.mount('#app')
  // 模型目录由后端下发的上架项决定；异步拉取不阻塞首屏，
  // 失败时 utils/model-catalog 自动回退本地演示目录。
  loadBackendCatalog()
}

// 入口兜底：mock chunk 加载失败（chunk 404 / CSP / 弱网）会让 createApp 永不执行，
// 浏览器只剩白屏且没有任何提示。这里保证至少给用户一个可操作提示。
bootstrap().catch(error => {
  console.error('[bootstrap failed]', error)
  const root = document.getElementById('app')
  if (root) {
    root.innerHTML = '<div style="padding:48px;text-align:center;font-size:15px;color:#606266">'
      + '页面加载失败，请刷新重试；若持续失败请联系管理员。</div>'
  }
})
