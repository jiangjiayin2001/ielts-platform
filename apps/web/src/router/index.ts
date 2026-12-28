import { createRouter, createWebHistory, type RouteRecordRaw, type RouterHistory } from 'vue-router'

import { ROUTES } from '../constants/routes'
import {
  homePathForRole,
  ROLE_ADMIN,
  ROLE_OPS,
  ROLE_STUDENT,
  type UserRole,
} from '../constants/roles'
import { useAuthStore } from '../stores/auth'

declare module 'vue-router' {
  interface RouteMeta {
    requiresAuth?: boolean
    requiresRole?: UserRole
    guestOnly?: boolean
    immersive?: boolean
    title?: string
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
    path: ROUTES.CHANGE_PASSWORD,
    name: 'change-password',
    component: () => import('../views/ChangePasswordView.vue'),
    meta: { requiresAuth: true, title: '修改密码' },
  },
  {
    path: ROUTES.STUDENT_HOME,
    name: 'student-home',
    component: () => import('../views/StudentHomeView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_STUDENT },
  },
  {
    path: ROUTES.STUDENT_GOALS,
    name: 'student-goals',
    component: () => import('../views/GoalsView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_STUDENT },
  },
  {
    // 真题模拟中心：按整套卷进入机考答题页，旧的单组练习折叠在底部。
    path: ROUTES.STUDENT_PRACTICE,
    name: 'student-practice',
    component: () => import('../views/PaperCenterView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_STUDENT },
  },
  {
    path: ROUTES.STUDENT_DRILLS,
    name: 'student-drills',
    component: () => import('../views/DrillCenterView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_STUDENT },
  },
  {
    path: ROUTES.STUDENT_PRACTICE_SETS,
    name: 'student-practice-sets',
    component: () => import('../views/PracticeView.vue'),
    // 精练答题页与真题机考共用沉浸式外观，不套站内菜单栏。
    meta: { requiresAuth: true, requiresRole: ROLE_STUDENT, immersive: true },
  },
  {
    path: ROUTES.STUDENT_PRACTICE_HISTORY,
    name: 'student-practice-history',
    component: () => import('../views/PracticeHistoryView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_STUDENT },
  },
  {
    path: ROUTES.STUDENT_PAPER_EXAM,
    name: 'student-paper-exam',
    component: () => import('../views/PaperExamView.vue'),
    // 机考页占满整屏，不套站内菜单栏，和真实雅思机考界面一致。
    meta: { requiresAuth: true, requiresRole: ROLE_STUDENT, immersive: true },
  },
  {
    path: ROUTES.STUDENT_PAPER_RESULT,
    name: 'student-paper-result',
    component: () => import('../views/PaperResultView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_STUDENT },
  },
  {
    path: ROUTES.STUDENT_VOCABULARY,
    name: 'student-vocabulary',
    component: () => import('../views/VocabularyView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_STUDENT },
  },
  {
    path: ROUTES.STUDENT_VOCABULARY_BOOKS,
    name: 'student-vocabulary-books',
    component: () => import('../views/VocabularyBooksView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_STUDENT },
  },
  {
    path: ROUTES.STUDENT_VOCABULARY_LIBRARY,
    name: 'student-vocabulary-library',
    component: () => import('../views/VocabularyLibraryView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_STUDENT },
  },
  {
    path: ROUTES.STUDENT_VOCABULARY_REVIEW,
    name: 'student-vocabulary-review',
    component: () => import('../views/VocabularyView.vue'),
    props: { mode: 'review' },
    meta: { requiresAuth: true, requiresRole: ROLE_STUDENT },
  },
  {
    path: ROUTES.STUDENT_VOCABULARY_NOTEBOOK,
    name: 'student-vocabulary-notebook',
    component: () => import('../views/VocabularyNotebookView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_STUDENT },
  },
  {
    path: ROUTES.STUDENT_VOCABULARY_MISTAKES,
    name: 'student-vocabulary-mistakes',
    component: () => import('../views/VocabularyMistakesView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_STUDENT },
  },
  {
    path: ROUTES.STUDENT_VOCABULARY_MISTAKES_PRACTICE,
    name: 'student-vocabulary-mistakes-practice',
    component: () => import('../views/VocabularyView.vue'),
    props: { mode: 'mistakes' },
    meta: { requiresAuth: true, requiresRole: ROLE_STUDENT },
  },
  {
    path: ROUTES.STUDENT_VOCABULARY_REPORT,
    name: 'student-vocabulary-report',
    component: () => import('../views/VocabularyReportView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_STUDENT },
  },
  {
    path: ROUTES.STUDENT_WRITING_REVIEWS,
    name: 'student-writing-reviews',
    component: () => import('../views/WritingReviewsView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_STUDENT },
  },
  {
    path: `${ROUTES.STUDENT_WRITING_REVIEWS}/:id`,
    name: 'student-writing-review-detail',
    component: () => import('../views/WritingReviewDetailView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_STUDENT },
  },
  {
    path: ROUTES.ADMIN_HOME,
    name: 'admin-home',
    component: () => import('../views/AdminHomeView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_ADMIN },
  },
  {
    path: ROUTES.ADMIN_ACCOUNTS,
    name: 'admin-accounts',
    component: () => import('../views/admin/AccountListView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_ADMIN, title: '账号管理' },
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
    redirect: ROUTES.ADMIN_QUESTION_SETS,
  },
  {
    path: ROUTES.ADMIN_PRACTICE_DETAIL,
    name: 'admin-practice-detail',
    component: () => import('../views/admin/AdminPracticeDetailView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_ADMIN },
  },
  {
    path: ROUTES.ADMIN_PAPERS,
    redirect: { path: ROUTES.ADMIN_CONTENT, query: { tab: 'papers' } },
  },
  {
    path: ROUTES.ADMIN_PAPER_DETAIL,
    name: 'admin-paper-detail',
    component: () => import('../views/admin/AdminPaperDetailView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_ADMIN },
  },
  {
    path: ROUTES.ADMIN_QUESTION_SETS,
    redirect: { path: ROUTES.ADMIN_CONTENT, query: { tab: 'bank' } },
  },
  {
    path: ROUTES.ADMIN_CONTENT,
    name: 'admin-content',
    component: () => import('../views/admin/AdminContentView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_ADMIN },
  },
  {
    path: ROUTES.ADMIN_VOCABULARY,
    name: 'admin-vocabulary',
    component: () => import('../views/admin/AdminVocabularyListView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_ADMIN },
  },
  {
    path: ROUTES.ADMIN_ASSETS,
    name: 'admin-assets',
    component: () => import('../views/admin/AdminAssetListView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_ADMIN },
  },
  {
    path: ROUTES.OPS_HOME,
    name: 'ops-overview',
    component: () => import('../views/ops/OpsOverviewView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_OPS },
  },
  {
    path: ROUTES.OPS_EVENTS,
    name: 'ops-events',
    component: () => import('../views/ops/OpsEventsView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_OPS },
  },
  {
    path: ROUTES.OPS_HEALTH,
    name: 'ops-health',
    component: () => import('../views/ops/HealthView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_OPS },
  },
  {
    path: ROUTES.OPS_SYSTEM,
    name: 'ops-system',
    component: () => import('../views/ops/OpsSystemView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_OPS },
  },
  {
    path: ROUTES.OPS_AUDIT,
    name: 'ops-audit',
    component: () => import('../views/ops/OpsAuditView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_OPS },
  },
  {
    path: ROUTES.OPS_API_DOCS,
    name: 'ops-api-docs',
    component: () => import('../views/ApiDocsView.vue'),
    meta: { requiresAuth: true, requiresRole: ROLE_OPS },
  },
  {
    // 旧地址 /docs 统一重定向到运维端接口文档页，文档从此必须登录且为运维角色。
    path: ROUTES.API_DOCS,
    redirect: ROUTES.OPS_API_DOCS,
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
      if (!auth.isAuthenticated) return true
      if (auth.mustChangePassword) return { path: ROUTES.CHANGE_PASSWORD }
      return { path: homePathForRole(auth.role) }
    }

    // 页面刷新后 accessToken 仅存内存，需凭 localStorage 中的 refreshToken 还原会话。
    if (to.meta.requiresAuth && !auth.isAuthenticated) {
      await auth.restoreSession()
    }

    // 强制改密优先于角色判断：除改密页与登录页外，任何路由都先回到 /change-password。
    if (
      auth.isAuthenticated &&
      auth.mustChangePassword &&
      to.path !== ROUTES.CHANGE_PASSWORD &&
      to.path !== ROUTES.LOGIN
    ) {
      return { path: ROUTES.CHANGE_PASSWORD }
    }

    if (!to.meta.requiresAuth) return true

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
