<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import AppButton from './AppButton.vue'
import BrandMark from './BrandMark.vue'
import { ROLE_STUDENT, homePathForRole, isOpsRole } from '../constants/roles'
import { ROUTES, isAuthRoute } from '../constants/routes'
import { useAuthStore } from '../stores/auth'

interface MenuItem {
  label: string
  path: string
  matchSubpath?: boolean
  extraPaths?: string[]
  routeNames?: string[]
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

const areaName = computed(() => {
  if (isOpsRole(auth.role)) return '运维中心'
  if (auth.isAdmin) return '管理后台'
  return '学员空间'
})
const brandPath = computed(() => (auth.isAuthenticated ? homePathForRole(auth.role) : ROUTES.ROOT))

const menuItems = computed<MenuItem[]>(() => {
  if (isOpsRole(auth.role)) {
    return [
      { label: '监控总览', path: ROUTES.OPS_HOME },
      { label: '消息流', path: ROUTES.OPS_EVENTS, matchSubpath: true },
      { label: '系统健康', path: ROUTES.OPS_HEALTH },
      { label: '系统与容量', path: ROUTES.OPS_SYSTEM },
      { label: '审计日志', path: ROUTES.OPS_AUDIT },
      { label: '接口文档', path: ROUTES.OPS_API_DOCS },
    ]
  }
  if (auth.isAdmin) {
    return [
      { label: '总览', path: ROUTES.ADMIN_HOME },
      { label: '学员管理', path: ROUTES.ADMIN_STUDENTS, matchSubpath: true },
      { label: '账号管理', path: ROUTES.ADMIN_ACCOUNTS, matchSubpath: true },
      {
        label: '题库与试卷',
        path: ROUTES.ADMIN_CONTENT,
        matchSubpath: true,
        routeNames: ['admin-practice-detail', 'admin-paper-detail'],
      },
      { label: '词库管理', path: ROUTES.ADMIN_VOCABULARY, matchSubpath: true },
      { label: '素材库', path: ROUTES.ADMIN_ASSETS, matchSubpath: true },
    ]
  }
  if (auth.role === ROLE_STUDENT) {
    return [
      {
        label: '我的',
        path: ROUTES.STUDENT_HOME,
        extraPaths: [ROUTES.STUDENT_GOALS],
      },
      {
        label: '真题模拟',
        path: ROUTES.STUDENT_PRACTICE,
        routeNames: ['student-practice-history', 'student-paper-result', 'student-paper-exam'],
      },
      {
        label: '题型精练',
        path: ROUTES.STUDENT_DRILLS,
        routeNames: ['student-practice-sets'],
      },
      {
        label: '背单词',
        path: ROUTES.STUDENT_VOCABULARY,
        routeNames: [
          'student-vocabulary-library',
          'student-vocabulary-review',
          'student-vocabulary-mistakes',
          'student-vocabulary-mistakes-practice',
          'student-vocabulary-report',
        ],
      },
      { label: '生词本', path: ROUTES.STUDENT_VOCABULARY_NOTEBOOK },
      { label: '写作批改', path: ROUTES.STUDENT_WRITING_REVIEWS, matchSubpath: true },
    ]
  }
  return []
})

function isActive(item: MenuItem): boolean {
  if (route.path === item.path) return true
  if (item.matchSubpath === true && route.path.startsWith(`${item.path}/`)) return true
  if (item.extraPaths?.includes(route.path)) return true
  if (item.routeNames && route.name && item.routeNames.includes(String(route.name))) return true
  return false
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
    <aside
      id="app-shell-drawer"
      class="app-shell__sidebar"
      :class="{ 'app-shell__sidebar--open': menuOpen }"
      data-testid="shell-drawer"
    >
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

      <div class="app-shell__account">
        <template v-if="auth.isAuthenticated">
          <span class="app-shell__nickname" data-testid="shell-nickname">
            {{ auth.displayName }}
          </span>
          <RouterLink
            class="app-shell__change-password"
            :to="ROUTES.CHANGE_PASSWORD"
            data-testid="shell-change-password"
            @click="closeMenu"
          >
            修改密码
          </RouterLink>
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
        </template>
        <RouterLink v-else class="app-shell__login" :to="ROUTES.LOGIN">登录</RouterLink>
      </div>
    </aside>

    <div v-if="menuOpen" class="app-shell__backdrop" aria-hidden="true" @click="closeMenu"></div>

    <main class="app-shell__main">
      <header class="app-shell__topbar">
        <button
          v-if="auth.isAuthenticated"
          type="button"
          class="app-shell__toggle"
          :aria-expanded="menuOpen"
          aria-controls="app-shell-drawer"
          data-testid="shell-menu-toggle"
          @click="menuOpen = !menuOpen"
        >
          {{ menuOpen ? '收起菜单' : '菜单' }}
        </button>
        <h1 v-if="route.meta.title" class="app-shell__title">{{ route.meta.title }}</h1>
        <div class="app-shell__breadcrumb" aria-hidden="true"></div>
      </header>

      <div class="app-shell__content">
        <slot />
      </div>
    </main>
  </div>
  <slot v-else />
</template>

<style scoped>
.app-shell {
  display: grid;
  grid-template-columns: 240px 1fr;
  min-height: 100vh;
}

.app-shell__sidebar {
  position: sticky;
  top: 0;
  display: flex;
  flex-direction: column;
  height: 100vh;
  background: var(--color-surface);
  border-right: 1px solid var(--color-border);
}

.app-shell__brand {
  display: flex;
  gap: 0.5rem;
  align-items: center;
  height: 64px;
  padding: 0 1rem;
  border-bottom: 1px solid var(--color-border);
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
  padding: 0.15rem 0.5rem;
  background: var(--color-primary-soft);
  border-radius: 999px;
  color: var(--color-primary);
  font-size: 0.72rem;
  font-weight: 700;
  white-space: nowrap;
}

.app-shell__nav {
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  flex: 1 1 auto;
  overflow-y: auto;
  padding: 0.75rem;
}

.app-shell__link {
  display: flex;
  align-items: center;
  height: 44px;
  padding: 0 0.75rem;
  color: var(--color-text-muted);
  border-radius: var(--radius-sm);
  font-size: 0.95rem;
  font-weight: 600;
  text-decoration: none;
  white-space: nowrap;
}

.app-shell__link:hover {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  text-decoration: none;
}

.app-shell__link--active {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  box-shadow: inset 3px 0 0 var(--color-primary);
}

.app-shell__account {
  display: grid;
  gap: 0.5rem;
  padding: 0.75rem 1rem;
  border-top: 1px solid var(--color-border);
  flex: 0 0 auto;
}

.app-shell__nickname {
  overflow: hidden;
  color: var(--color-text);
  font-size: 0.9rem;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.app-shell__change-password {
  display: inline-flex;
  align-items: center;
  padding: 0.35rem 0;
  color: var(--color-text-muted);
  font-size: 0.86rem;
  font-weight: 600;
  text-decoration: none;
}

.app-shell__change-password:hover {
  color: var(--color-primary);
  text-decoration: none;
}

.app-shell__account .app-shell__logout {
  padding: 0.45rem 0.75rem;
  font-size: 0.84rem;
}

.app-shell__login {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 0.5rem 0.9rem;
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-size: 0.9rem;
  font-weight: 600;
  text-decoration: none;
}

.app-shell__main {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.app-shell__topbar {
  display: flex;
  gap: 0.75rem;
  align-items: center;
  min-height: 0;
  padding: 0.5rem clamp(1.25rem, 3vw, 2rem) 0;
}

.app-shell__title {
  margin: 0;
  font-size: 1.1rem;
}

.app-shell__breadcrumb {
  flex: 1 1 auto;
}

.app-shell__toggle {
  display: none;
  align-items: center;
  padding: 0.45rem 0.9rem;
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-size: 0.9rem;
  font-weight: 600;
  cursor: pointer;
}

.app-shell__content {
  width: 100%;
  max-width: 72rem;
  margin: 0 auto;
  padding: clamp(1.25rem, 3vw, 2rem);
}

.app-shell__backdrop {
  position: fixed;
  inset: 0;
  z-index: 55;
  background: var(--color-backdrop);
}

@media (max-width: 1023px) {
  .app-shell {
    grid-template-columns: 1fr;
  }

  .app-shell__sidebar {
    position: fixed;
    top: 0;
    left: 0;
    z-index: 60;
    width: 240px;
    transform: translateX(-100%);
    transition: transform 0.2s ease;
    box-shadow: var(--shadow-card);
  }

  .app-shell__sidebar--open {
    transform: translateX(0);
  }

  .app-shell__toggle {
    display: inline-flex;
  }
}
</style>
