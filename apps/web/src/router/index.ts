import { createRouter, createWebHistory, type RouteRecordRaw, type RouterHistory } from 'vue-router'

import { ROUTES } from '../constants/routes'
import { homePathForRole, ROLE_ADMIN, ROLE_STUDENT, type UserRole } from '../constants/roles'
import { useAuthStore } from '../stores/auth'

declare module 'vue-router' {
  interface RouteMeta {
    requiresAuth?: boolean
    requiresRole?: UserRole
    guestOnly?: boolean
  }
}

export const routes: RouteRecordRaw[] = [
  {
    // 首页只做介绍，进不进入系统由页面上的按钮决定。
    path: ROUTES.ROOT,
    component: () => import('../views/LandingView.vue'),
  },
  {
    path: ROUTES.LOGIN,
    name: 'login',
    component: () => import('../views/LoginView.vue'),
    meta: { guestOnly: true },
  },
  {
    path: ROUTES.REGISTER,
    name: 'register',
    component: () => import('../views/RegisterView.vue'),
    meta: { guestOnly: true },
  },
  {
    path: ROUTES.STUDENT_HOME,
    name: 'student-home',
    component: () => import('../views/StudentHomeView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_STUDENT },
  },
  {
    // 练习页只对学员开放；管理员令牌在后端 /api/v1/practice/** 已被拒绝。
    path: ROUTES.STUDENT_PRACTICE,
    name: 'student-practice',
    component: () => import('../views/PracticeView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_STUDENT },
  },
  {
    // 练习历史与练习页同款守卫：后端按令牌限定为本人已交卷记录。
    path: ROUTES.STUDENT_PRACTICE_HISTORY,
    name: 'student-practice-history',
    component: () => import('../views/PracticeHistoryView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_STUDENT },
  },
  {
    path: ROUTES.ADMIN_HOME,
    name: 'admin-home',
    component: () => import('../views/AdminHomeView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_ADMIN },
  },
  {
    path: ROUTES.ADMIN_STUDENTS,
    name: 'admin-students',
    component: () => import('../views/admin/StudentListView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_ADMIN },
  },
  {
    path: `${ROUTES.ADMIN_STUDENTS}/:id`,
    name: 'admin-student-detail',
    component: () => import('../views/admin/StudentDetailView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_ADMIN },
  },
  {
    path: ROUTES.ADMIN_PRACTICE,
    name: 'admin-practice',
    component: () => import('../views/admin/AdminPracticeListView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_ADMIN },
  },
  {
    path: ROUTES.ADMIN_PRACTICE_DETAIL,
    name: 'admin-practice-detail',
    component: () => import('../views/admin/AdminPracticeDetailView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_ADMIN },
  },
  {
    // 接口文档公开可读：契约里本来就写明了鉴权方式，前端不需要再拦。
    path: ROUTES.API_DOCS,
    name: 'api-docs',
    component: () => import('../views/ApiDocsView.vue'),
  },
  {
    path: ROUTES.FORBIDDEN,
    name: 'forbidden',
    component: () => import('../views/ForbiddenView.vue'),
  },
  {
    path: ROUTES.NOT_FOUND,
    name: 'not-found',
    component: () => import('../views/NotFoundView.vue'),
  },
  {
    path: '/:pathMatch(.*)*',
    name: 'catch-all',
    component: () => import('../views/NotFoundView.vue'),
  },
]

export function createAppRouter(history: RouterHistory = createWebHistory()) {
  const instance = createRouter({ history, routes })

  instance.beforeEach(async (to) => {
    const auth = useAuthStore()

    if (to.meta.guestOnly) {
      return auth.isAuthenticated ? { path: homePathForRole(auth.role) } : true
    }

    if (!to.meta.requiresAuth) return true

    // 页面刷新后 accessToken 仅存内存，需凭 localStorage 中的 refreshToken 还原会话。
    if (!auth.isAuthenticated) {
      await auth.restoreSession()
    }

    if (!auth.isAuthenticated) {
      return { path: ROUTES.LOGIN, query: { redirect: to.fullPath } }
    }

    // 前端角色拦截仅用于体验，真正的权限边界在后端；角色不符时整页交给 /403 渲染。
    if (to.meta.requiresRole && auth.role !== to.meta.requiresRole) {
      return { path: ROUTES.FORBIDDEN, query: { required: to.meta.requiresRole } }
    }

    return true
  })

  return instance
}

export const router = createAppRouter()
