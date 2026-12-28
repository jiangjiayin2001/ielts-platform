/** 前端路由路径唯一来源，禁止在组件或 store 中硬编码路径字面量。 */
export const ROUTES = {
  /** 站点根路径：对外介绍首页，是否进入系统由页面按钮决定。 */
  ROOT: '/',
  LOGIN: '/login',
  REGISTER: '/register',
  STUDENT_HOME: '/app',
  STUDENT_GOALS: '/app/goals',
  STUDENT_PRACTICE: '/app/practice',
  /** 题型精练：按题型 / 场景挑题组练。 */
  STUDENT_DRILLS: '/app/drills',
  /** 旧版单组练习列表与答题页，保留给题型精练的答题与详解入口。 */
  STUDENT_PRACTICE_SETS: '/app/practice/sets',
  STUDENT_PRACTICE_HISTORY: '/app/practice/history',
  STUDENT_PAPER_EXAM: '/app/papers/:paperId/:skill',
  STUDENT_PAPER_RESULT: '/app/papers/:paperId/:skill/result',
  STUDENT_VOCABULARY: '/app/vocabulary',
  /** 词书选择：没选词书时词汇模块的入口，选书 + 确认学习计划。 */
  STUDENT_VOCABULARY_BOOKS: '/app/vocabulary/books',
  STUDENT_VOCABULARY_LIBRARY: '/app/vocabulary/library',
  STUDENT_VOCABULARY_NOTEBOOK: '/app/vocabulary/notebook',
  /** 每日复习：从学过的词里抽一批，今天到期的优先。 */
  STUDENT_VOCABULARY_REVIEW: '/app/vocabulary/review',
  /** 错词本：答错过且还没连续答对 2 次的词 + 薄弱词诊断。 */
  STUDENT_VOCABULARY_MISTAKES: '/app/vocabulary/mistakes',
  /** 错词重练：只从错词本里取词，复用学习卡。 */
  STUDENT_VOCABULARY_MISTAKES_PRACTICE: '/app/vocabulary/mistakes/practice',
  /** 学习报告：周报 / 月报。 */
  STUDENT_VOCABULARY_REPORT: '/app/vocabulary/report',
  /** 写作批改列表与详情（T39），仅学员可见。 */
  STUDENT_WRITING_REVIEWS: '/app/writing/reviews',
  /** 全站共用改密页（学员 / 管理员 / 运维），登录后即可访问。 */
  CHANGE_PASSWORD: '/change-password',
  ADMIN_HOME: '/admin',
  ADMIN_ACCOUNTS: '/admin/accounts',
  ADMIN_STUDENTS: '/admin/students',
  ADMIN_PRACTICE: '/admin/practice',
  ADMIN_PRACTICE_DETAIL: '/admin/practice/:id',
  ADMIN_PAPERS: '/admin/papers',
  ADMIN_PAPER_DETAIL: '/admin/papers/:id',
  ADMIN_QUESTION_SETS: '/admin/question-sets',
  /** 管理端「题库与试卷」合并页；顶部页签用 query `tab=papers|bank` 控制。 */
  ADMIN_CONTENT: '/admin/content',
  ADMIN_VOCABULARY: '/admin/vocabulary',
  ADMIN_ASSETS: '/admin/assets',
  /** 运维中心（T52）：仅 OPS 角色可访问。 */
  OPS_HOME: '/ops',
  OPS_EVENTS: '/ops/events',
  OPS_HEALTH: '/ops/health',
  /** 系统与容量（T98）：运行时、上传存储、数据库连接池与表容量、缓存、数据量。 */
  OPS_SYSTEM: '/ops/system',
  /** 审计日志（T98）：管理员与运维敏感操作的追溯查询。 */
  OPS_AUDIT: '/ops/audit',
  OPS_API_DOCS: '/ops/api-docs',
  /** 接口文档旧地址：重定向到运维端文档页（需登录且为 OPS）。 */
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

export function adminContentPath(tab: 'papers' | 'bank' = 'papers'): string {
  return `${ROUTES.ADMIN_CONTENT}?tab=${tab}`
}

export function paperExamPath(paperId: string, skill: string): string {
  return `${ROUTES.STUDENT_HOME}/papers/${encodeURIComponent(paperId)}/${encodeURIComponent(skill)}`
}

export function paperResultPath(paperId: string, skill: string): string {
  return `${paperExamPath(paperId, skill)}/result`
}

export function writingReviewDetailPath(reviewId: string): string {
  return `${ROUTES.STUDENT_WRITING_REVIEWS}/${encodeURIComponent(reviewId)}`
}

/** 题型精练的答题 / 详解页：`?set=<题组 id>&result=<会话 id>` 直接落在详解态。 */
export function drillResultLocation(
  questionSetId: string,
  sessionId: string,
): { path: string; query: Record<string, string> } {
  return { path: ROUTES.STUDENT_PRACTICE_SETS, query: { set: questionSetId, result: sessionId } }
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
