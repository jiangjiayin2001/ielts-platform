<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import AppButton from './AppButton.vue'
import BrandMark from './BrandMark.vue'
import { ROLE_STUDENT, homePathForRole } from '../constants/roles'
import { ROUTES, isAuthRoute } from '../constants/routes'
import { useAuthStore } from '../stores/auth'

interface MenuItem {
  label: string
  path: string
  matchSubpath?: boolean
}

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const menuOpen = ref(false)

// 对外首页、登录注册与错误页保持纯净，不套站内菜单栏。
const showShell = computed(() => {
  if (route.meta.immersive === true) return false
  const path = route.path
  if (path === ROUTES.ROOT || isAuthRoute(path)) return false
  if (path === ROUTES.FORBIDDEN || path === ROUTES.NOT_FOUND || route.name === 'catch-all') {
    return false
  }
  return true
})

const areaName = computed(() => (auth.isAdmin ? '管理后台' : '学员空间'))
const brandPath = computed(() => (auth.isAuthenticated ? homePathForRole(auth.role) : ROUTES.ROOT))

const menuItems = computed<MenuItem[]>(() => {
  if (auth.isAdmin) {
    return [
      { label: '学员管理', path: ROUTES.ADMIN_STUDENTS, matchSubpath: true },
      { label: '试卷管理', path: ROUTES.ADMIN_PAPERS, matchSubpath: true },
      { label: '题库管理', path: ROUTES.ADMIN_QUESTION_SETS, matchSubpath: true },
      { label: '词库管理', path: ROUTES.ADMIN_VOCABULARY, matchSubpath: true },
      { label: '接口文档', path: ROUTES.API_DOCS },
    ]
  }
  if (auth.role === ROLE_STUDENT) {
    return [
      { label: '仪表盘', path: ROUTES.STUDENT_HOME },
      { label: '真题模拟', path: ROUTES.STUDENT_PRACTICE },
      { label: '题型精练', path: ROUTES.STUDENT_DRILLS },
      { label: '背单词', path: ROUTES.STUDENT_VOCABULARY },
      { label: '生词本', path: ROUTES.STUDENT_VOCABULARY_NOTEBOOK },
      { label: '写作批改', path: ROUTES.STUDENT_WRITING_REVIEWS, matchSubpath: true },
      { label: '学习目标', path: ROUTES.STUDENT_GOALS },
      { label: '我的账号', path: `${ROUTES.STUDENT_HOME}#account` },
    ]
  }
  return []
})

function isActive(item: MenuItem): boolean {
  return (
    route.path === item.path ||
    (item.matchSubpath === true && route.path.startsWith(`${item.path}/`))
  )
}

function closeMenu(): void {
  menuOpen.value = false
}

watch(() => route.path, closeMenu)

async function onLogout(): Promise<void> {
  closeMenu()
  await auth.logout()
  await router.replace(ROUTES.LOGIN)
}
</script>

<template>
  <div v-if="showShell" class="app-shell">
    <header class="app-shell__header">
      <div class="app-shell__inner">
        <div class="app-shell__brand">
          <RouterLink
            class="app-shell__logo"
            :to="brandPath"
            data-testid="shell-brand"
            @click="closeMenu"
          >
            <BrandMark />
            <span>岸上雅思</span>
          </RouterLink>
          <span v-if="auth.isAuthenticated" class="app-shell__area" data-testid="shell-area">
            {{ areaName }}
          </span>
        </div>

        <nav class="app-shell__nav" aria-label="主菜单" data-testid="shell-nav">
          <RouterLink
            v-for="item in menuItems"
            :key="item.path"
            class="app-shell__link"
            :class="{ 'app-shell__link--active': isActive(item) }"
            :aria-current="isActive(item) ? 'page' : undefined"
            :to="item.path"
            :data-testid="`shell-menu-${item.path}`"
            @click="closeMenu"
          >
            {{ item.label }}
          </RouterLink>
        </nav>

        <div class="app-shell__user">
          <template v-if="auth.isAuthenticated">
            <span class="app-shell__nickname" data-testid="shell-nickname">
              {{ auth.displayName }}
            </span>
            <AppButton
              type="button"
              variant="secondary"
              class="app-shell__logout"
              data-testid="shell-logout"
              :loading="auth.isLoading"
              @click="onLogout"
            >
              退出登录
            </AppButton>
            <button
              type="button"
              class="app-shell__toggle"
              :aria-expanded="menuOpen"
              aria-controls="app-shell-drawer"
              data-testid="shell-menu-toggle"
              @click="menuOpen = !menuOpen"
            >
              {{ menuOpen ? '收起菜单' : '菜单' }}
            </button>
          </template>
          <RouterLink v-else class="app-shell__login" :to="ROUTES.LOGIN">登录</RouterLink>
        </div>
      </div>
    </header>

    <nav
      v-if="menuOpen && menuItems.length > 0"
      id="app-shell-drawer"
      class="app-shell__drawer"
      aria-label="折叠菜单"
      data-testid="shell-drawer"
    >
      <RouterLink
        v-for="item in menuItems"
        :key="item.path"
        class="app-shell__drawer-link"
        :class="{ 'app-shell__drawer-link--active': isActive(item) }"
        :aria-current="isActive(item) ? 'page' : undefined"
        :to="item.path"
        @click="closeMenu"
      >
        {{ item.label }}
      </RouterLink>
    </nav>

    <div class="app-shell__content">
      <slot />
    </div>
  </div>
  <slot v-else />
</template>

<style scoped>
.app-shell {
  min-height: 100vh;
}

.app-shell__header {
  position: sticky;
  top: 0;
  z-index: 50;
  height: var(--app-shell-height);
  background: var(--color-surface-glass);
  border-bottom: 1px solid var(--color-border);
  backdrop-filter: blur(12px);
}

.app-shell__inner {
  display: flex;
  gap: 1rem;
  align-items: center;
  justify-content: space-between;
  width: min(100%, 78rem);
  height: 100%;
  margin: 0 auto;
  padding: 0 clamp(1rem, 3vw, 2rem);
}

.app-shell__brand {
  display: flex;
  gap: 0.75rem;
  align-items: center;
  flex: 0 0 auto;
}

.app-shell__logo {
  display: inline-flex;
  gap: 0.4rem;
  align-items: center;
  color: var(--color-primary);
  font-size: 1rem;
  font-weight: 700;
  text-decoration: none;
  white-space: nowrap;
}

.app-shell__logo:hover {
  color: var(--color-primary);
  text-decoration: none;
}

.app-shell__area {
  padding: 0.2rem 0.6rem;
  background: var(--color-primary-soft);
  border-radius: 999px;
  color: var(--color-primary);
  font-size: 0.8rem;
  font-weight: 700;
  white-space: nowrap;
}

.app-shell__nav {
  display: flex;
  gap: 0.35rem;
  align-items: stretch;
  height: 100%;
}

.app-shell__link {
  display: inline-flex;
  align-items: center;
  padding: 0 0.95rem;
  color: var(--color-text-muted);
  font-size: 0.94rem;
  font-weight: 600;
  text-decoration: none;
  border-bottom: 3px solid transparent;
  white-space: nowrap;
}

.app-shell__link:hover {
  color: var(--color-primary);
  text-decoration: none;
}

.app-shell__link--active {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-bottom-color: var(--color-primary);
}

.app-shell__user {
  display: flex;
  gap: 0.75rem;
  align-items: center;
  flex: 0 0 auto;
}

.app-shell__nickname {
  max-width: 8rem;
  overflow: hidden;
  color: var(--color-text-muted);
  font-size: 0.9rem;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.app-shell__user .app-shell__logout {
  width: auto;
  padding: 0.45rem 0.9rem;
  font-size: 0.88rem;
}

.app-shell__toggle,
.app-shell__login {
  display: none;
  padding: 0.45rem 0.9rem;
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-size: 0.9rem;
  font-weight: 600;
  text-decoration: none;
  cursor: pointer;
}

.app-shell__drawer {
  position: sticky;
  top: var(--app-shell-height);
  z-index: 40;
  display: grid;
  gap: 0.35rem;
  padding: 0.75rem clamp(1rem, 3vw, 2rem);
  background: var(--color-surface);
  border-bottom: 1px solid var(--color-border);
}

.app-shell__drawer-link {
  display: block;
  padding: 0.7rem 0.9rem;
  color: var(--color-text-muted);
  border-radius: var(--radius-sm);
  font-size: 0.96rem;
  font-weight: 600;
  text-decoration: none;
}

.app-shell__drawer-link--active {
  color: var(--color-primary);
  background: var(--color-primary-soft);
}

.app-shell__content {
  min-height: calc(100vh - var(--app-shell-height));
}

@media (max-width: 1023px) {
  .app-shell__nav,
  .app-shell__logout {
    display: none;
  }

  .app-shell__toggle,
  .app-shell__login {
    display: inline-flex;
  }

  .app-shell__nickname {
    max-width: 5rem;
  }
}
</style>
