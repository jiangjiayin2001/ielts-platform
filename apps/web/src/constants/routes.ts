/** 前端路由路径唯一来源，禁止在组件或 store 中硬编码路径字面量。 */
export const ROUTES = {
  /** 站点根路径：对外介绍首页，是否进入系统由页面按钮决定。 */
  ROOT: '/',
  LOGIN: '/login',
  REGISTER: '/register',
  STUDENT_HOME: '/app',
  STUDENT_PRACTICE: '/app/practice',
  /** 旧版单组练习列表与答题页，保留为底部折叠区的入口。 */
  STUDENT_PRACTICE_SETS: '/app/practice/sets',
  STUDENT_PRACTICE_HISTORY: '/app/practice/history',
  STUDENT_PAPER_EXAM: '/app/papers/:paperId/:skill',
  STUDENT_PAPER_RESULT: '/app/papers/:paperId/:skill/result',
  STUDENT_VOCABULARY: '/app/vocabulary',
  ADMIN_HOME: '/admin',
  ADMIN_STUDENTS: '/admin/students',
  ADMIN_PRACTICE: '/admin/practice',
  ADMIN_PRACTICE_DETAIL: '/admin/practice/:id',
  ADMIN_PAPERS: '/admin/papers',
  ADMIN_PAPER_DETAIL: '/admin/papers/:id',
  ADMIN_VOCABULARY: '/admin/vocabulary',
  /** 接口文档（Swagger UI），公开可读，内容来自 contracts/openapi/platform.yaml。 */
  API_DOCS: '/docs',
  FORBIDDEN: '/403',
  NOT_FOUND: '/not-found',
} as const

export function adminStudentDetailPath(studentId: string): string {
  return `${ROUTES.ADMIN_STUDENTS}/${encodeURIComponent(studentId)}`
}

export function adminPracticeDetailPath(questionSetId: string): string {
  return `${ROUTES.ADMIN_PRACTICE}/${encodeURIComponent(questionSetId)}`
}

export function adminPaperDetailPath(paperId: string): string {
  return `${ROUTES.ADMIN_PAPERS}/${encodeURIComponent(paperId)}`
}

export function paperExamPath(paperId: string, skill: string): string {
  return `${ROUTES.STUDENT_HOME}/papers/${encodeURIComponent(paperId)}/${encodeURIComponent(skill)}`
}

export function paperResultPath(paperId: string, skill: string): string {
  return `${paperExamPath(paperId, skill)}/result`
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
