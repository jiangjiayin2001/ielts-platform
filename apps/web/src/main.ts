import { createPinia } from 'pinia'
import { createApp } from 'vue'

import { setAuthHooks } from './api/http'
import App from './App.vue'
import { ROUTES } from './constants/routes'
import { router } from './router'
import { useAuthStore } from './stores/auth'
import './styles.css'

// 版本更新后，仍停留在旧页面的浏览器会拿不到已下线的分包（表现为“操作没成功”）。
// 这里捕获一次分包加载失败并整页刷新，让用户自动切到新版本，而不是卡在报错上。
window.addEventListener('vite:preloadError', (event) => {
  event.preventDefault()
  const KEY = 'ashore:chunk-reload-at'
  try {
    const last = Number(window.sessionStorage.getItem(KEY) ?? '0')
    if (Date.now() - last < 10_000) return
    window.sessionStorage.setItem(KEY, String(Date.now()))
  } catch {
    // 存储不可用时仍然刷新一次。
  }
  window.location.reload()
})

const app = createApp(App)
const pinia = createPinia()

app.use(pinia)
app.use(router)

const auth = useAuthStore(pinia)
setAuthHooks({
  getAccessToken: () => auth.accessToken,
  getRefreshToken: () => auth.refreshToken,
  onTokensRefreshed: (tokens) => auth.applyTokens(tokens),
  onSessionExpired: () => {
    auth.clearSession()
    if (router.currentRoute.value.path !== ROUTES.LOGIN) {
      void router.replace({
        path: ROUTES.LOGIN,
        query: { redirect: router.currentRoute.value.fullPath },
      })
    }
  },
})

app.mount('#app')
