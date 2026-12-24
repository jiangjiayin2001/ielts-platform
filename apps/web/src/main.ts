import { createPinia } from 'pinia'
import { createApp } from 'vue'

import { setAuthHooks } from './api/http'
import App from './App.vue'
import { ROUTES } from './constants/routes'
import { router } from './router'
import { useAuthStore } from './stores/auth'
import './styles.css'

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
