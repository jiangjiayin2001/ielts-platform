/** 前端路由路径唯一来源，禁止在组件或 store 中硬编码路径字面量。 */
export const ROUTES = {
  /** 站点根路径：对外介绍首页，是否进入系统由页面按钮决定。 */
  ROOT: '/',
  LOGIN: '/login',
  REGISTER: '/register',
  STUDENT_HOME: '/app',
  STUDENT_PRACTICE: '/app/practice',
  STUDENT_PRACTICE_HISTORY: '/app/practice/history',
  ADMIN_HOME: '/admin',
  ADMIN_STUDENTS: '/admin/students',
  FORBIDDEN: '/403',
  NOT_FOUND: '/not-found',
} as const

export function adminStudentDetailPath(studentId: string): string {
  return `${ROUTES.ADMIN_STUDENTS}/${encodeURIComponent(studentId)}`
}

export const AUTH_ROUTES = [ROUTES.LOGIN, ROUTES.REGISTER] as const

export function isAuthRoute(path: string): boolean {
  return (AUTH_ROUTES as readonly string[]).includes(path)
}

/** 仅允许站内绝对路径作为 redirect，避免开放重定向。 */
export function safeRedirectPath(raw: unknown): string | null {
  if (typeof raw !== 'string' || !raw.startsWith('/') || raw.startsWith('//')) {
    return null
  }
  return raw
}
