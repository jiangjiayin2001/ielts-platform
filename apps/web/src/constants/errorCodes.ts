import type { ApiErrorCode, ApiErrorDetail } from '../api/types'

/** 客户端归一化后的错误码：后端固定错误码 + 网络/未知兜底。 */
export type ClientErrorCode = ApiErrorCode | 'NETWORK_ERROR' | 'UNKNOWN_ERROR'

/** error.code → 中文提示的唯一映射表；禁止在组件中直接展示后端 message。 */
export const ERROR_MESSAGES: Record<ClientErrorCode, string> = {
  VALIDATION_ERROR: '提交的信息有误，请检查后重试',
  EMAIL_ALREADY_EXISTS: '该邮箱已注册，去登录',
  INVALID_CREDENTIALS: '邮箱或密码不正确',
  UNAUTHORIZED: '登录状态已失效，请重新登录',
  TOKEN_EXPIRED: '登录状态已过期，请重新登录',
  TOKEN_REVOKED: '登录状态已失效，请重新登录',
  RATE_LIMITED: '尝试过于频繁，请 {seconds} 秒后重试',
  INTERNAL_ERROR: '服务暂时不可用，请稍后重试',
  SERVICE_UNAVAILABLE: '服务暂时不可用，请稍后重试',
  NOT_FOUND: '没有找到你要看的内容',
  METHOD_NOT_ALLOWED: '这个操作暂时无法完成',
  FORBIDDEN: '当前账号不能访问这里',
  STUDENT_NOT_FOUND: '该学员不存在或已被移除',
  STUDENT_STATUS_CONFLICT: '该学员状态已被其他管理员修改，已为你刷新最新数据',
  EXPORT_TOO_LARGE: '数据量过大，请先缩小筛选范围',
  PRACTICE_QUESTION_SET_NOT_FOUND: '该练习组不存在或已下架',
  PRACTICE_SESSION_NOT_FOUND: '该练习记录不存在',
  PRACTICE_SESSION_ALREADY_SUBMITTED: '这套题已经提交过，不能重复提交',
  PRACTICE_SESSION_NOT_SUBMITTED: '这套题还没有提交，先完成答题',
  PRACTICE_DATA_CORRUPT: '题目内容异常，请联系管理员',
  PRACTICE_PAPER_NOT_FOUND: '这套试卷不存在或已下架',
  ADMIN_PRACTICE_QUESTION_SET_NOT_FOUND: '这套题目集不存在或已被移除',
  ADMIN_PRACTICE_QUESTION_SEQ_CONFLICT: '题目集刚被其他人改过，正在刷新',
  ADMIN_PRACTICE_QUESTION_NOT_FOUND: '这道题不存在或已被移除',
  ADMIN_PRACTICE_QUESTION_LAST_ONE: '题组至少要保留一道题，如需清空请直接删除题组',
  ADMIN_PRACTICE_QUESTION_IN_USE:
    '这道题已经有学员作答记录，删掉会让历史成绩失真；建议直接修改题目内容，或把整个题组下架。',
  ADMIN_PRACTICE_PAPER_NOT_FOUND: '这套试卷不存在或已被移除',
  ADMIN_PRACTICE_PAPER_PART_CONFLICT: 'Part 顺序或题号与已有题目冲突，已为你刷新最新数据',
  ADMIN_PRACTICE_PAPER_HAS_SESSIONS: '这套卷已有学员作答记录，不能删除',
  ADMIN_PRACTICE_QUESTION_SET_IN_PAPER: '这是试卷里的一个部分，请到试卷里删除',
  VOCAB_WORD_NOT_FOUND: '这个单词不存在或已被移除',
  VOCABULARY_BOOK_NOT_FOUND: '该词书不存在，请刷新后重试。',
  VOCABULARY_BOOK_NOT_ADDED: '请先把这本词书加入学习，再继续操作。',
  VOCABULARY_BOOK_REQUIRED: '请先选择至少一本词书，再开始背单词。',
  VOCABULARY_BOOK_EMPTY: '这本词书还没有单词，换一本词书试试。',
  VOCABULARY_PLAN_INVALID: '学习计划参数不合法。',
  ADMIN_VOCAB_WORD_NOT_FOUND: '这个单词不存在或已被移除',
  ADMIN_VOCAB_WORD_EXISTS: '词库里已经有这个单词了',
  ACCOUNT_NOT_FOUND: '账号不存在，可能已被删除，请刷新列表',
  ACCOUNT_NOT_MANAGEABLE: '运维账号不能在管理端操作',
  ACCOUNT_SELF_OPERATION: '不能操作自己的账号，请让另一位管理员处理',
  ACCOUNT_ROLE_NOT_ALLOWED: '不支持的角色',
  ACCOUNT_STATUS_NOT_ALLOWED: '不支持的状态变更',
  LAST_ADMIN_PROTECTED: '这是最后一个可用的管理员，不能停用或降级',
  WEAK_PASSWORD:
    '密码需为 8–20 位，且同时包含大写字母、小写字母、数字和英文符号各至少 1 个（例如 Ashore@2026）',
  PASSWORD_UNCHANGED: '新密码不能和原密码相同',
  ASSET_TYPE_NOT_ALLOWED: '不支持这种文件格式',
  ASSET_TOO_LARGE: '文件超过大小限制',
  ASSET_NOT_FOUND: '这个文件不存在或已被删除',
  PAPER_QUESTION_NUMBER_DUPLICATED: '题号与已有题目重复，请换一个题号',
  PAPER_IMPORT_INVALID: '试卷包内容有误，请检查后再导入',
  PAPER_PART_NOT_FOUND: '试卷里的这个部分不存在，可能已被删除',
  NETWORK_ERROR: '网络好像不太稳定，请稍后再试',
  UNKNOWN_ERROR: '操作没成功，请稍后再试',
}

/** 字段级校验错误中文提示（按 details[].field 定位，不展示后端英文 reason）。 */
export const FIELD_ERROR_MESSAGES: Record<string, string> = {
  email: '请输入有效的邮箱地址',
  password:
    '密码需为 8–20 位，且同时包含大写字母、小写字母、数字和英文符号各至少 1 个（例如 Ashore@2026）',
  passwordCharset: '密码只能用英文字母、数字和英文符号（如 ! @ # $ %），不能用中文、空格或全角标点',
  displayName: '昵称需为 1–50 个字符',
  timezone: '请选择有效的时区',
  locale: '请选择有效的语言',
  refreshToken: '登录状态已失效，请重新登录',
  status: '请选择有效的学员状态',
  reason: '请填写 1–200 字的停用原因',
  expectedStatus: '这个状态没有变化，无需重复操作',
  questionSetId: '请选择有效的练习组',
  sessionId: '练习记录无效，请重新开始',
  answers: '请完成全部题目后再提交',
  'answers.questionId': '题目与当前练习组不匹配',
  'answers.answer': '答案不能为空，且不超过 500 字',
  elapsedSeconds: '答题用时无效',
  title: '请填写题目集标题，且不超过 100 个字',
  scene: '场景不能超过 32 个字',
  difficulty: '请选择有效的难度',
  published: '上架状态无效，请重新选择',
  sortOrder: '排序需为 0–9999 的整数',
  skill: '请选择技能',
  level: '请选择等级',
  licenseStatus: '请选择许可状态',
  limit: '每页条数无效，请重新选择',
  keyword: '搜索内容不能超过 100 个字',
  type: '请选择题型',
  content: '题目内容格式不对，请检查题干和选项',
  'content.prompt': '请填写题干',
  'content.options': '请至少填写两个不为空的选项内容',
  answer: '正确答案格式不对，请重新选择',
  'answer.value': '请选择或填写有效的正确答案',
  explanation: '解析格式不对，请检查后重试',
  'explanation.text': '请填写解析内容',
  module: '请选择试卷模块',
  description: '说明不能超过 500 个字',
  sourceLabel: '题源标签不能超过 64 个字',
  source: '题源不能超过 120 个字',
  partOrder: 'Part 顺序需为 1–40 的整数',
  partLabel: 'Part 标注不能超过 32 个字',
  instructions: '说明不能超过 1000 个字',
  passageText: '阅读原文不能超过 20000 个字',
  audioUrl: '音频地址不能超过 512 个字符',
  durationSeconds: '时长需为 0–86400 秒之间的整数',
  questions: '请至少添加 1 道题目，且题号连续、题型有效',
  questionNumber: '题号需为 1–40 的整数',
  'questions.number': '题号需为 1–40 且在同一 Part 内连续',
  'questions.type': '题型无效，请选择白名单中的题型',
  'questions.content': '题目内容格式不对，请检查占位符与选项',
  'questions.answer': '正确答案格式不对，请检查后重试',
  page: '页码无效',
  size: '每页条数无效，请重新选择',
  pageSize: '每页条数无效，请重新选择',
  word: '请填写单词拼写，且不超过 80 个字符',
  phonetic: '音标不能超过 120 个字符',
  partOfSpeech: '词性不能超过 32 个字符',
  meaningCn: '请填写中文释义，且不超过 255 个字',
  meaningEn: '英文释义不能超过 255 个字符',
  exampleSentence: '例句不能超过 500 个字符',
  exampleTranslation: '例句译文不能超过 500 个字符',
  tags: '标签不能超过 255 个字符',
  result: '请选择「认识」「不确定」或「忘了」',
  wordId: '这个单词不存在或已被移除',
  note: '备注不能超过 200 个字',
  words: '请粘贴 1–500 个单词的列表',
  targetOverall: '目标总分需在 0 到 9 之间，且以 0.5 为步进',
  targetListening: '听力目标分需在 0 到 9 之间，且以 0.5 为步进',
  targetReading: '阅读目标分需在 0 到 9 之间，且以 0.5 为步进',
  targetWriting: '写作目标分需在 0 到 9 之间，且以 0.5 为步进',
  targetSpeaking: '口语目标分需在 0 到 9 之间，且以 0.5 为步进',
  examDate: '请选择有效的考试日期',
  dailyMinutes: '每日可学时长需为 15 到 720 分钟之间的整数',
  essayText: '作文正文至少需要 30 个英文单词',
  taskType: '请选择写作任务类型',
  promptText: '请填写题目要求',
  currentPassword: '请输入原密码',
  newPassword:
    '新密码需为 8–20 位，且同时包含大写字母、小写字母、数字和英文符号各至少 1 个（例如 Ashore@2026）',
  role: '请选择角色',
  file: '请选择要上传的文件',
  kind: '请选择文件类型',
  permissions: 'permissions',
  'content.pool': '匹配池至少填写 2 项，且编号不能重复',
  'content.blankCount': '填空数量需与题干里的占位符一致',
  'content.minWords': '作文字数下限需为 50–1000 的整数',
  'content.bulletPoints': '提示点最多 5 条，且每条都要有内容',
  number: '题号需为不小于 1 的整数',
  'answer.values': '正确答案格式不对，请重新选择',
  assetId: '这个文件不存在或已被删除',
}

export const ERROR_CODES = {
  VALIDATION_ERROR: 'VALIDATION_ERROR',
  EMAIL_ALREADY_EXISTS: 'EMAIL_ALREADY_EXISTS',
  INVALID_CREDENTIALS: 'INVALID_CREDENTIALS',
  UNAUTHORIZED: 'UNAUTHORIZED',
  TOKEN_EXPIRED: 'TOKEN_EXPIRED',
  TOKEN_REVOKED: 'TOKEN_REVOKED',
  RATE_LIMITED: 'RATE_LIMITED',
  INTERNAL_ERROR: 'INTERNAL_ERROR',
  SERVICE_UNAVAILABLE: 'SERVICE_UNAVAILABLE',
  NOT_FOUND: 'NOT_FOUND',
  METHOD_NOT_ALLOWED: 'METHOD_NOT_ALLOWED',
  FORBIDDEN: 'FORBIDDEN',
  STUDENT_NOT_FOUND: 'STUDENT_NOT_FOUND',
  STUDENT_STATUS_CONFLICT: 'STUDENT_STATUS_CONFLICT',
  EXPORT_TOO_LARGE: 'EXPORT_TOO_LARGE',
  PRACTICE_QUESTION_SET_NOT_FOUND: 'PRACTICE_QUESTION_SET_NOT_FOUND',
  PRACTICE_SESSION_NOT_FOUND: 'PRACTICE_SESSION_NOT_FOUND',
  PRACTICE_SESSION_ALREADY_SUBMITTED: 'PRACTICE_SESSION_ALREADY_SUBMITTED',
  PRACTICE_SESSION_NOT_SUBMITTED: 'PRACTICE_SESSION_NOT_SUBMITTED',
  PRACTICE_DATA_CORRUPT: 'PRACTICE_DATA_CORRUPT',
  PRACTICE_PAPER_NOT_FOUND: 'PRACTICE_PAPER_NOT_FOUND',
  ADMIN_PRACTICE_QUESTION_SET_NOT_FOUND: 'ADMIN_PRACTICE_QUESTION_SET_NOT_FOUND',
  ADMIN_PRACTICE_QUESTION_SEQ_CONFLICT: 'ADMIN_PRACTICE_QUESTION_SEQ_CONFLICT',
  ADMIN_PRACTICE_QUESTION_NOT_FOUND: 'ADMIN_PRACTICE_QUESTION_NOT_FOUND',
  ADMIN_PRACTICE_QUESTION_LAST_ONE: 'ADMIN_PRACTICE_QUESTION_LAST_ONE',
  ADMIN_PRACTICE_QUESTION_IN_USE: 'ADMIN_PRACTICE_QUESTION_IN_USE',
  ADMIN_PRACTICE_PAPER_NOT_FOUND: 'ADMIN_PRACTICE_PAPER_NOT_FOUND',
  ADMIN_PRACTICE_PAPER_PART_CONFLICT: 'ADMIN_PRACTICE_PAPER_PART_CONFLICT',
  ADMIN_PRACTICE_PAPER_HAS_SESSIONS: 'ADMIN_PRACTICE_PAPER_HAS_SESSIONS',
  ADMIN_PRACTICE_QUESTION_SET_IN_PAPER: 'ADMIN_PRACTICE_QUESTION_SET_IN_PAPER',
  VOCAB_WORD_NOT_FOUND: 'VOCAB_WORD_NOT_FOUND',
  VOCABULARY_BOOK_NOT_FOUND: 'VOCABULARY_BOOK_NOT_FOUND',
  VOCABULARY_BOOK_NOT_ADDED: 'VOCABULARY_BOOK_NOT_ADDED',
  VOCABULARY_BOOK_REQUIRED: 'VOCABULARY_BOOK_REQUIRED',
  VOCABULARY_BOOK_EMPTY: 'VOCABULARY_BOOK_EMPTY',
  VOCABULARY_PLAN_INVALID: 'VOCABULARY_PLAN_INVALID',
  ADMIN_VOCAB_WORD_NOT_FOUND: 'ADMIN_VOCAB_WORD_NOT_FOUND',
  ADMIN_VOCAB_WORD_EXISTS: 'ADMIN_VOCAB_WORD_EXISTS',
  ACCOUNT_NOT_FOUND: 'ACCOUNT_NOT_FOUND',
  ACCOUNT_NOT_MANAGEABLE: 'ACCOUNT_NOT_MANAGEABLE',
  ACCOUNT_SELF_OPERATION: 'ACCOUNT_SELF_OPERATION',
  ACCOUNT_ROLE_NOT_ALLOWED: 'ACCOUNT_ROLE_NOT_ALLOWED',
  ACCOUNT_STATUS_NOT_ALLOWED: 'ACCOUNT_STATUS_NOT_ALLOWED',
  LAST_ADMIN_PROTECTED: 'LAST_ADMIN_PROTECTED',
  WEAK_PASSWORD: 'WEAK_PASSWORD',
  PASSWORD_UNCHANGED: 'PASSWORD_UNCHANGED',
  ASSET_TYPE_NOT_ALLOWED: 'ASSET_TYPE_NOT_ALLOWED',
  ASSET_TOO_LARGE: 'ASSET_TOO_LARGE',
  ASSET_NOT_FOUND: 'ASSET_NOT_FOUND',
  PAPER_QUESTION_NUMBER_DUPLICATED: 'PAPER_QUESTION_NUMBER_DUPLICATED',
  PAPER_IMPORT_INVALID: 'PAPER_IMPORT_INVALID',
  PAPER_PART_NOT_FOUND: 'PAPER_PART_NOT_FOUND',
  NETWORK_ERROR: 'NETWORK_ERROR',
  UNKNOWN_ERROR: 'UNKNOWN_ERROR',
} as const satisfies Record<ClientErrorCode, ClientErrorCode>

export function isClientErrorCode(code: unknown): code is ClientErrorCode {
  return typeof code === 'string' && code in ERROR_MESSAGES
}

export interface FormatMessageOptions {
  retryAfterSeconds?: number
  traceId?: string
}

/** 把后端错误码统一映射为中文文案；未知错误回落到通用文案，不展示技术编号。 */
export function formatErrorMessage(code: unknown, options: FormatMessageOptions = {}): string {
  const known = isClientErrorCode(code)
  const resolvedCode: ClientErrorCode = known ? code : 'UNKNOWN_ERROR'
  const template = ERROR_MESSAGES[resolvedCode]
  const seconds = options.retryAfterSeconds ?? 60
  return template.replace('{seconds}', String(seconds))
}

/** 从 VALIDATION_ERROR 的 details 中提取字段 → 中文提示映射。 */
export function mapFieldErrors(details: ApiErrorDetail[] = []): Record<string, string> {
  const result: Record<string, string> = {}
  for (const detail of details) {
    if (typeof detail.field === 'string' && detail.field.length > 0) {
      result[detail.field] =
        FIELD_ERROR_MESSAGES[detail.field] ?? ERROR_MESSAGES[ERROR_CODES.VALIDATION_ERROR]
    }
  }
  return result
}
