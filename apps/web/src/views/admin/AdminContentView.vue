<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import {
  addAdminPaperPart,
  addAdminPaperQuestion,
  createAdminPaper,
  deleteAdminPaper,
  deleteAdminPaperPart,
  deleteAdminPaperQuestion,
  exportAdminPaper,
  extractAdminPaperQuestion,
  getAdminPaper,
  listAdminPapers,
  updateAdminPaper,
  updateAdminPaperQuestion,
} from '../../api/adminPapers'
import { listAdminQuestions } from '../../api/adminQuestionSets'
import {
  addLibraryQuestion,
  createLibraryQuestionSet,
  deleteAdminQuestionSet,
  deleteLibraryQuestion,
  getAdminQuestionSet,
  listAdminQuestionSets,
  patchAdminQuestionSet,
  updateLibraryQuestion,
} from '../../api/adminQuestionSets'
import { ApiClientError } from '../../api/http'
import type {
  AdminPaperDetail,
  AdminPaperPackage,
  AdminPaperPart,
  AdminPaperQuestion,
  AdminPaperSummary,
  AdminQuestionCreated,
  AdminQuestionBody,
  AdminQuestionSetItem,
  AdminQuestionSetLibraryDetail,
  CreateAdminPaperPartRequest,
  CreateAdminPaperRequest,
  CreateQuestionSetWithQuestionsRequest,
  PageMeta,
  PatchAdminQuestionSetRequest,
} from '../../api/types'
import AdminQuestionSetFormDialog from '../../components/AdminQuestionSetFormDialog.vue'
import AppButton from '../../components/AppButton.vue'
import AppConfirmDialog from '../../components/AppConfirmDialog.vue'
import ContentAddPartDialog from '../../components/admin/ContentAddPartDialog.vue'
import ContentBankDetail from '../../components/admin/ContentBankDetail.vue'
import ContentBankQuestionPickerDialog from '../../components/admin/ContentBankQuestionPickerDialog.vue'
import ContentNewPaperDialog from '../../components/admin/ContentNewPaperDialog.vue'
import ContentNewQuestionSetDialog from '../../components/admin/ContentNewQuestionSetDialog.vue'
import ContentPaperDetail from '../../components/admin/ContentPaperDetail.vue'
import QuestionEditorDialog from '../../components/admin/QuestionEditorDialog.vue'
import {
  CONTENT_BANK_PAGE_SIZE,
  CONTENT_PAPER_PAGE_SIZE,
  CONTENT_SEARCH_DEBOUNCE_MS,
  CONTENT_TEXT,
  contentSkillLabel,
  type NewPaperFormValue,
  type NewQuestionSetFormValue,
} from '../../constants/contentAdmin'
import { ERROR_CODES, formatErrorMessage, mapFieldErrors } from '../../constants/errorCodes'
import {
  adminQuestionSetPartNumber,
  adminQuestionSetSkillOrder,
  type AdminQuestionSetFormValue,
} from '../../constants/questionSetsAdmin'
import { ROUTES } from '../../constants/routes'
import {
  editorStateFromLegacy,
  editorStateFromQuestionBody,
  type EditorQuestionState,
} from '../../utils/adminContentQuestion'

type ContentTab = 'papers' | 'bank'

type SetFormInitial = Partial<AdminQuestionSetItem> &
  Partial<
    Pick<
      AdminQuestionSetLibraryDetail,
      'level' | 'instructions' | 'passageText' | 'audioUrl' | 'sourceLabel'
    >
  >

type EditorTarget =
  | { kind: 'paper-create'; paperId: string; partId: string }
  | { kind: 'paper-edit'; paperId: string; partId: string; questionId: string }
  | { kind: 'bank-create'; setId: string }
  | { kind: 'bank-edit'; setId: string; questionId: string }

type ConfirmKind = 'paper' | 'part' | 'paper-question' | 'bank-set' | 'bank-question'

interface ConfirmTarget {
  kind: ConfirmKind
  paperId: string
  partId: string
  setId: string
  questionId: string
}

const route = useRoute()
const router = useRouter()
const activeTab = computed<ContentTab>(() => (route.query.tab === 'bank' ? 'bank' : 'papers'))

const pageError = ref('')
const pageInfo = ref('')
const extractNotice = ref<{ title: string } | null>(null)

const papers = ref<AdminPaperSummary[]>([])
const paperPage = ref(1)
const paperPageMeta = ref<PageMeta | null>(null)
const paperSearch = ref('')
const loadingPapers = ref(false)
const paperLoadFailed = ref(false)
let paperSearchTimer: ReturnType<typeof setTimeout> | null = null
let paperListToken = 0

const bankSets = ref<AdminQuestionSetItem[]>([])
const bankPage = ref(1)
const bankPageSize = ref(CONTENT_BANK_PAGE_SIZE)
const bankTotal = ref(0)
const bankSearch = ref('')
const loadingBank = ref(false)
const bankLoadFailed = ref(false)
let bankSearchTimer: ReturnType<typeof setTimeout> | null = null
let bankListToken = 0

const selectedPaperId = ref('')
const paperDetail = ref<AdminPaperDetail | null>(null)
const loadingPaperDetail = ref(false)
const extractingQuestionId = ref('')
let paperDetailToken = 0

const selectedSetId = ref('')
const bankDetail = ref<AdminQuestionSetLibraryDetail | null>(null)
const bankQuestions = ref<AdminQuestionCreated[]>([])
const loadingBankDetail = ref(false)
let bankDetailToken = 0

const newPaperOpen = ref(false)
const newPaperLoading = ref(false)
const newPaperError = ref('')

const newSetOpen = ref(false)
const newSetLoading = ref(false)
const newSetError = ref('')

const addPartOpen = ref(false)
const addPartLoading = ref(false)
const addPartError = ref('')

const pickerOpen = ref(false)
const pickerPaperId = ref('')
const pickerPartId = ref('')

const editorOpen = ref(false)
const editorMode = ref<'create' | 'edit'>('create')
const editorInitial = ref<EditorQuestionState | null>(null)
const editorNextNumber = ref(1)
const editorLoading = ref(false)
const editorError = ref('')
const editorTarget = ref<EditorTarget | null>(null)

const attrOpen = ref(false)
const attrLoading = ref(false)
const attrError = ref('')
const attrFieldErrors = ref<Record<string, string>>({})
const attrInitial = ref<SetFormInitial | null>(null)

const confirmOpen = ref(false)
const confirmLoading = ref(false)
const confirmError = ref('')
const confirmTitle = ref('')
const confirmDescription = ref('')
const confirmTarget = ref<ConfirmTarget | null>(null)

const paperTotalPages = computed(() => Math.max(1, paperPageMeta.value?.totalPages ?? 1))
const bankTotalPages = computed(() =>
  Math.max(1, Math.ceil(bankTotal.value / Math.max(1, bankPageSize.value))),
)

interface BankGroup {
  key: string
  title: string
  items: AdminQuestionSetItem[]
  questionCount: number
}

/**
 * 题库按「试卷 + Part」存放，所以左侧列表也按试卷分组：
 * 同一份试卷的 Part 1…Part 4 排在一起，没有归属试卷的题组放到最后的「独立题组」。
 */
const bankGroups = computed<BankGroup[]>(() => {
  const map = new Map<string, BankGroup>()
  for (const set of bankSets.value) {
    const title = set.paperTitle?.trim() || CONTENT_TEXT.bankIndependentGroup
    let group = map.get(title)
    if (!group) {
      group = { key: title, title, items: [], questionCount: 0 }
      map.set(title, group)
    }
    group.items.push(set)
    group.questionCount += set.questionCount
  }
  const groups = [...map.values()]
  for (const group of groups) group.items.sort(compareBankSets)
  return groups.sort((a, b) => {
    const aIndependent = a.title === CONTENT_TEXT.bankIndependentGroup
    const bIndependent = b.title === CONTENT_TEXT.bankIndependentGroup
    if (aIndependent !== bIndependent) return aIndependent ? 1 : -1
    return a.title.localeCompare(b.title, 'zh-Hans-CN')
  })
})

function compareBankSets(a: AdminQuestionSetItem, b: AdminQuestionSetItem): number {
  const bySkill = adminQuestionSetSkillOrder(a.skill) - adminQuestionSetSkillOrder(b.skill)
  if (bySkill !== 0) return bySkill
  const byPart = adminQuestionSetPartNumber(a.partLabel) - adminQuestionSetPartNumber(b.partLabel)
  if (byPart !== 0) return byPart
  if (a.sortOrder !== b.sortOrder) return a.sortOrder - b.sortOrder
  return a.title.localeCompare(b.title, 'zh-Hans-CN')
}

/** 题组在题库列表里的副标题：带上 Part 名，读起来就是「Part 1 · 听力 · 10 题」。 */
function bankSetMeta(set: AdminQuestionSetItem): string {
  const summary = CONTENT_TEXT.bankSummary(contentSkillLabel(set.skill), set.questionCount)
  const part = set.partLabel?.trim()
  return part ? `${part} · ${summary}` : summary
}

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return formatErrorMessage(error.code)
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

function toFirstFieldError(error: unknown): string {
  if (error instanceof ApiClientError && error.code === ERROR_CODES.VALIDATION_ERROR) {
    const fields = mapFieldErrors(error.details)
    const first = Object.values(fields)[0]
    if (first) return first
  }
  return toErrorMessage(error)
}

function clearSearchTimers(): void {
  if (paperSearchTimer) {
    clearTimeout(paperSearchTimer)
    paperSearchTimer = null
  }
  if (bankSearchTimer) {
    clearTimeout(bankSearchTimer)
    bankSearchTimer = null
  }
}

onBeforeUnmount(() => {
  clearSearchTimers()
})

function clearPageNotices(): void {
  pageError.value = ''
  pageInfo.value = ''
  extractNotice.value = null
}

function switchTab(tab: ContentTab): void {
  if (tab === activeTab.value) return
  void router.replace({ path: ROUTES.ADMIN_CONTENT, query: { tab } })
}

async function loadPapers(): Promise<void> {
  const token = ++paperListToken
  loadingPapers.value = true
  paperLoadFailed.value = false
  try {
    const data = await listAdminPapers({
      q: paperSearch.value.trim() || undefined,
      // 界面页码从 1 开始，接口按契约使用 0 基页索引。
      page: Math.max(0, paperPage.value - 1),
      size: CONTENT_PAPER_PAGE_SIZE,
    })
    if (token !== paperListToken) return
    papers.value = data.items
    paperPageMeta.value = data.page
  } catch (error) {
    if (token !== paperListToken) return
    papers.value = []
    paperPageMeta.value = null
    paperLoadFailed.value = true
    pageError.value = toErrorMessage(error)
  } finally {
    if (token === paperListToken) loadingPapers.value = false
  }
}

async function loadBankSets(): Promise<void> {
  const token = ++bankListToken
  loadingBank.value = true
  bankLoadFailed.value = false
  try {
    const data = await listAdminQuestionSets({
      keyword: bankSearch.value.trim() || undefined,
      page: bankPage.value,
      limit: CONTENT_BANK_PAGE_SIZE,
    })
    if (token !== bankListToken) return
    bankSets.value = data.items
    bankPage.value = data.page
    bankPageSize.value = data.pageSize || CONTENT_BANK_PAGE_SIZE
    bankTotal.value = data.total
  } catch (error) {
    if (token !== bankListToken) return
    bankSets.value = []
    bankTotal.value = 0
    bankLoadFailed.value = true
    pageError.value = toErrorMessage(error)
  } finally {
    if (token === bankListToken) loadingBank.value = false
  }
}

async function loadPaperDetail(id: string): Promise<void> {
  const token = ++paperDetailToken
  loadingPaperDetail.value = true
  try {
    const detail = await getAdminPaper(id)
    if (token !== paperDetailToken) return
    if (selectedPaperId.value === id) paperDetail.value = detail
  } catch (error) {
    if (token !== paperDetailToken) return
    if (selectedPaperId.value === id) {
      paperDetail.value = null
      pageError.value = toErrorMessage(error)
    }
  } finally {
    if (token === paperDetailToken) loadingPaperDetail.value = false
  }
}

async function loadBankSetDetail(id: string): Promise<void> {
  const token = ++bankDetailToken
  loadingBankDetail.value = true
  try {
    const [detail, questions] = await Promise.all([getAdminQuestionSet(id), listAdminQuestions(id)])
    if (token !== bankDetailToken) return
    if (selectedSetId.value === id) {
      bankDetail.value = detail
      bankQuestions.value = questions
    }
  } catch (error) {
    if (token !== bankDetailToken) return
    if (selectedSetId.value === id) {
      bankDetail.value = null
      bankQuestions.value = []
      pageError.value = toErrorMessage(error)
    }
  } finally {
    if (token === bankDetailToken) loadingBankDetail.value = false
  }
}

watch(
  activeTab,
  (tab) => {
    clearPageNotices()
    paperDetailToken += 1
    bankDetailToken += 1
    selectedPaperId.value = ''
    paperDetail.value = null
    loadingPaperDetail.value = false
    extractingQuestionId.value = ''
    selectedSetId.value = ''
    bankDetail.value = null
    bankQuestions.value = []
    loadingBankDetail.value = false
    paperPage.value = 1
    bankPage.value = 1
    paperSearch.value = ''
    bankSearch.value = ''
    clearSearchTimers()
    if (tab === 'papers') void loadPapers()
    else void loadBankSets()
  },
  { immediate: true },
)

function onPaperSearchInput(): void {
  if (paperSearchTimer) clearTimeout(paperSearchTimer)
  paperSearchTimer = setTimeout(() => {
    paperSearchTimer = null
    paperPage.value = 1
    void loadPapers()
  }, CONTENT_SEARCH_DEBOUNCE_MS)
}

function onBankSearchInput(): void {
  if (bankSearchTimer) clearTimeout(bankSearchTimer)
  bankSearchTimer = setTimeout(() => {
    bankSearchTimer = null
    bankPage.value = 1
    void loadBankSets()
  }, CONTENT_SEARCH_DEBOUNCE_MS)
}

function retryPapers(): void {
  pageError.value = ''
  void loadPapers()
}

function retryBank(): void {
  pageError.value = ''
  void loadBankSets()
}

function changePaperPage(next: number): void {
  const target = Math.min(Math.max(1, next), paperTotalPages.value)
  if (target === paperPage.value) return
  paperPage.value = target
  void loadPapers()
}

function changeBankPage(next: number): void {
  const target = Math.min(Math.max(1, next), bankTotalPages.value)
  if (target === bankPage.value) return
  bankPage.value = target
  void loadBankSets()
}

function paperSummaryLine(paper: AdminPaperSummary): string {
  const skills = paper.skills ?? []
  const skillText =
    skills.length > 0
      ? skills.map((summary) => contentSkillLabel(summary.skill)).join('/')
      : CONTENT_TEXT.paperSkillFallback
  const partCount = skills.reduce((total, summary) => total + (summary.partCount ?? 0), 0)
  return CONTENT_TEXT.paperListSummary(skillText, partCount, paper.questionCount)
}

function selectPaper(id: string): void {
  clearPageNotices()
  selectedPaperId.value = id
  paperDetail.value = null
  loadingPaperDetail.value = true
  void loadPaperDetail(id)
}

function selectBankSet(id: string): void {
  clearPageNotices()
  selectedSetId.value = id
  bankDetail.value = null
  bankQuestions.value = []
  loadingBankDetail.value = true
  void loadBankSetDetail(id)
}

function openNewPaper(): void {
  newPaperError.value = ''
  newPaperOpen.value = true
}

function closeNewPaper(): void {
  if (newPaperLoading.value) return
  newPaperOpen.value = false
  newPaperError.value = ''
}

function openNewSet(): void {
  newSetError.value = ''
  newSetOpen.value = true
}

function closeNewSet(): void {
  if (newSetLoading.value) return
  newSetOpen.value = false
  newSetError.value = ''
}

function openCreateDialog(): void {
  if (activeTab.value === 'papers') openNewPaper()
  else openNewSet()
}

async function onNewPaperSubmit(value: NewPaperFormValue): Promise<void> {
  if (newPaperLoading.value) return
  newPaperLoading.value = true
  newPaperError.value = ''
  // CreateAdminPaperRequest 没有 difficulty 字段：value.difficulty 仅界面收集，不随创建请求提交。
  const body: CreateAdminPaperRequest = {
    title: value.title,
    module: value.module,
    ...(value.sourceLabel ? { sourceLabel: value.sourceLabel } : {}),
  }
  try {
    const created = await createAdminPaper(body)
    newPaperOpen.value = false
    clearPageNotices()
    paperDetailToken += 1
    loadingPaperDetail.value = false
    selectedPaperId.value = created.id
    paperDetail.value = created
    void loadPapers()
  } catch (error) {
    newPaperError.value = toFirstFieldError(error)
  } finally {
    newPaperLoading.value = false
  }
}

async function onNewSetSubmit(value: NewQuestionSetFormValue): Promise<void> {
  if (newSetLoading.value) return
  newSetLoading.value = true
  newSetError.value = ''
  const body: CreateQuestionSetWithQuestionsRequest = {
    skill: value.skill,
    title: value.title,
    level: value.level,
    ...(value.instructions.trim() ? { instructions: value.instructions.trim() } : {}),
  }
  try {
    const created = await createLibraryQuestionSet(body)
    newSetOpen.value = false
    clearPageNotices()
    bankDetailToken += 1
    loadingBankDetail.value = false
    selectedSetId.value = created.id
    bankDetail.value = created
    bankQuestions.value = []
    void loadBankSets()
    if (value.addQuestion) openBankQuestionCreate()
  } catch (error) {
    newSetError.value = toFirstFieldError(error)
  } finally {
    newSetLoading.value = false
  }
}

async function onPaperTitleSave(title: string): Promise<void> {
  const paper = paperDetail.value
  if (!paper) return
  try {
    const updated = await updateAdminPaper(paper.id, { title })
    if (selectedPaperId.value === paper.id) paperDetail.value = updated
    pageError.value = ''
    pageInfo.value = CONTENT_TEXT.titleSaved
    void loadPapers()
  } catch (error) {
    pageInfo.value = ''
    pageError.value = toErrorMessage(error)
  }
}

function downloadPaperPackage(pkg: AdminPaperPackage, title: string): void {
  if (typeof URL === 'undefined' || typeof URL.createObjectURL !== 'function') return
  const blob = new Blob([JSON.stringify(pkg, null, 2)], { type: 'application/json' })
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = `${title || 'paper'}.json`
  anchor.click()
  URL.revokeObjectURL(url)
}

async function onExportPaper(): Promise<void> {
  const paper = paperDetail.value
  if (!paper) return
  try {
    const pkg = await exportAdminPaper(paper.id)
    downloadPaperPackage(pkg, paper.title)
    pageError.value = ''
    pageInfo.value = CONTENT_TEXT.exportSuccess
  } catch (error) {
    pageInfo.value = ''
    pageError.value = toErrorMessage(error)
  }
}

function onImportPaper(): void {
  pageError.value = ''
  pageInfo.value = CONTENT_TEXT.importHint
}

function onEditPart(): void {
  pageError.value = ''
  pageInfo.value = CONTENT_TEXT.partEditUnsupported
}

function openAddPart(): void {
  addPartError.value = ''
  addPartOpen.value = true
}

function closeAddPart(): void {
  if (addPartLoading.value) return
  addPartOpen.value = false
  addPartError.value = ''
}

async function onAddPartSubmit(payload: CreateAdminPaperPartRequest): Promise<void> {
  const paper = paperDetail.value
  if (!paper || addPartLoading.value) return
  addPartLoading.value = true
  addPartError.value = ''
  try {
    await addAdminPaperPart(paper.id, payload)
    addPartOpen.value = false
    pageInfo.value = ''
    await loadPaperDetail(paper.id)
    void loadPapers()
  } catch (error) {
    addPartError.value = toFirstFieldError(error)
  } finally {
    addPartLoading.value = false
  }
}

function openBankPicker(part: AdminPaperPart): void {
  const paper = paperDetail.value
  if (!paper) return
  pickerPaperId.value = paper.id
  pickerPartId.value = part.id
  pickerOpen.value = true
}

function closeBankPicker(): void {
  pickerOpen.value = false
}

function onBankQuestionsAdded(count: number): void {
  pageError.value = ''
  pageInfo.value = CONTENT_TEXT.bankQuestionsAdded(count)
  const paperId = pickerPaperId.value
  if (paperId && selectedPaperId.value === paperId) void loadPaperDetail(paperId)
  void loadPapers()
}

function nextNumberFromList(numbers: readonly (number | null | undefined)[]): number {
  const valid = numbers.filter(
    (value): value is number => typeof value === 'number' && Number.isInteger(value) && value > 0,
  )
  return valid.length === 0 ? 1 : Math.max(...valid) + 1
}

function openPaperQuestionCreate(part: AdminPaperPart): void {
  const paper = paperDetail.value
  if (!paper) return
  editorTarget.value = { kind: 'paper-create', paperId: paper.id, partId: part.id }
  editorMode.value = 'create'
  editorInitial.value = null
  editorNextNumber.value = nextNumberFromList(part.questions.map((question) => question.number))
  editorError.value = ''
  editorOpen.value = true
}

function openPaperQuestionEdit(part: AdminPaperPart, question: AdminPaperQuestion): void {
  const paper = paperDetail.value
  if (!paper) return
  const initial = editorStateFromLegacy(question, question.number)
  if (!initial) {
    pageError.value = CONTENT_TEXT.editorCorruptData
    return
  }
  editorTarget.value = {
    kind: 'paper-edit',
    paperId: paper.id,
    partId: part.id,
    questionId: question.id,
  }
  editorMode.value = 'edit'
  editorInitial.value = initial
  editorNextNumber.value = question.number
  editorError.value = ''
  editorOpen.value = true
}

function openBankQuestionCreate(): void {
  const setId = selectedSetId.value
  if (!setId) return
  pageError.value = ''
  editorTarget.value = { kind: 'bank-create', setId }
  editorMode.value = 'create'
  editorInitial.value = null
  editorNextNumber.value = nextNumberFromList(bankQuestions.value.map((question) => question.seq))
  editorError.value = ''
  editorOpen.value = true
}

function openBankQuestionEdit(question: AdminQuestionCreated): void {
  const setId = selectedSetId.value
  if (!setId) return
  const initial = editorStateFromQuestionBody(question, question.seq)
  if (!initial) {
    pageError.value = CONTENT_TEXT.editorCorruptData
    return
  }
  editorTarget.value = { kind: 'bank-edit', setId, questionId: question.id }
  editorMode.value = 'edit'
  editorInitial.value = initial
  editorNextNumber.value = question.seq
  editorError.value = ''
  editorOpen.value = true
}

function closeEditor(): void {
  if (editorLoading.value) return
  editorOpen.value = false
  editorError.value = ''
  editorInitial.value = null
  editorTarget.value = null
}

async function onEditorSubmit(body: AdminQuestionBody): Promise<void> {
  const target = editorTarget.value
  if (!target || editorLoading.value) return
  editorLoading.value = true
  editorError.value = ''
  try {
    if (target.kind === 'paper-create') {
      await addAdminPaperQuestion(target.paperId, target.partId, body)
    } else if (target.kind === 'paper-edit') {
      await updateAdminPaperQuestion(target.paperId, target.partId, target.questionId, body)
    } else if (target.kind === 'bank-create') {
      await addLibraryQuestion(target.setId, body)
    } else {
      await updateLibraryQuestion(target.setId, target.questionId, body)
    }
    editorOpen.value = false
    editorError.value = ''
    editorInitial.value = null
    editorTarget.value = null
    pageInfo.value = ''
    if (target.kind === 'paper-create' || target.kind === 'paper-edit') {
      await loadPaperDetail(target.paperId)
      void loadPapers()
    } else {
      await loadBankSetDetail(target.setId)
      void loadBankSets()
    }
  } catch (error) {
    editorError.value = toFirstFieldError(error)
  } finally {
    editorLoading.value = false
  }
}

async function onExtractQuestion(
  part: AdminPaperPart,
  question: AdminPaperQuestion,
): Promise<void> {
  const paper = paperDetail.value
  if (!paper || extractingQuestionId.value) return
  extractingQuestionId.value = question.id
  pageError.value = ''
  pageInfo.value = ''
  try {
    const result = await extractAdminPaperQuestion(paper.id, part.id, question.id)
    extractNotice.value = { title: result.title }
  } catch (error) {
    extractNotice.value = null
    pageError.value = toErrorMessage(error)
  } finally {
    extractingQuestionId.value = ''
  }
}

function openConfirm(target: ConfirmTarget, title: string, description: string): void {
  confirmTarget.value = target
  confirmTitle.value = title
  confirmDescription.value = description
  confirmError.value = ''
  confirmOpen.value = true
}

function askDeletePaper(): void {
  const paper = paperDetail.value
  if (!paper) return
  openConfirm(
    { kind: 'paper', paperId: paper.id, partId: '', setId: '', questionId: '' },
    CONTENT_TEXT.confirmDeletePaperTitle,
    CONTENT_TEXT.confirmDeletePaperDescription,
  )
}

function askDeletePart(part: AdminPaperPart): void {
  const paper = paperDetail.value
  if (!paper) return
  openConfirm(
    { kind: 'part', paperId: paper.id, partId: part.id, setId: '', questionId: '' },
    CONTENT_TEXT.confirmDeletePartTitle,
    CONTENT_TEXT.confirmDeletePartDescription(part.partOrder, part.questions.length),
  )
}

function askDeletePaperQuestion(part: AdminPaperPart, question: AdminPaperQuestion): void {
  const paper = paperDetail.value
  if (!paper) return
  openConfirm(
    {
      kind: 'paper-question',
      paperId: paper.id,
      partId: part.id,
      setId: '',
      questionId: question.id,
    },
    CONTENT_TEXT.confirmDeleteQuestionTitle,
    CONTENT_TEXT.confirmDeletePaperQuestionDescription,
  )
}

function askDeleteBankSet(): void {
  const detail = bankDetail.value
  if (!detail) return
  openConfirm(
    { kind: 'bank-set', paperId: '', partId: '', setId: detail.id, questionId: '' },
    CONTENT_TEXT.confirmDeleteBankSetTitle,
    CONTENT_TEXT.confirmDeleteBankSetDescription(
      bankQuestions.value.length || detail.questionCount,
    ),
  )
}

function askDeleteBankQuestion(question: AdminQuestionCreated): void {
  const setId = selectedSetId.value
  if (!setId) return
  openConfirm(
    { kind: 'bank-question', paperId: '', partId: '', setId, questionId: question.id },
    CONTENT_TEXT.confirmDeleteQuestionTitle,
    CONTENT_TEXT.confirmDeleteBankQuestionDescription,
  )
}

function cancelConfirm(): void {
  if (confirmLoading.value) return
  confirmOpen.value = false
  confirmError.value = ''
  confirmTarget.value = null
}

async function confirmDelete(): Promise<void> {
  const target = confirmTarget.value
  if (!target || confirmLoading.value) return
  confirmLoading.value = true
  confirmError.value = ''
  try {
    if (target.kind === 'paper') {
      await deleteAdminPaper(target.paperId)
      confirmOpen.value = false
      paperDetailToken += 1
      selectedPaperId.value = ''
      paperDetail.value = null
      pageInfo.value = ''
      await loadPapers()
    } else if (target.kind === 'part') {
      await deleteAdminPaperPart(target.paperId, target.partId)
      confirmOpen.value = false
      pageInfo.value = ''
      await loadPaperDetail(target.paperId)
      void loadPapers()
    } else if (target.kind === 'paper-question') {
      await deleteAdminPaperQuestion(target.paperId, target.partId, target.questionId)
      confirmOpen.value = false
      pageInfo.value = ''
      await loadPaperDetail(target.paperId)
      void loadPapers()
    } else if (target.kind === 'bank-set') {
      await deleteAdminQuestionSet(target.setId)
      confirmOpen.value = false
      bankDetailToken += 1
      selectedSetId.value = ''
      bankDetail.value = null
      bankQuestions.value = []
      pageInfo.value = ''
      await loadBankSets()
    } else {
      await deleteLibraryQuestion(target.setId, target.questionId)
      confirmOpen.value = false
      pageInfo.value = ''
      await loadBankSetDetail(target.setId)
      void loadBankSets()
    }
  } catch (error) {
    confirmError.value = toErrorMessage(error)
  } finally {
    confirmLoading.value = false
  }
}

function openEditMeta(): void {
  const detail = bankDetail.value
  if (!detail) return
  attrInitial.value = {
    title: detail.title,
    skill: detail.skill,
    level: detail.level,
    sourceLabel: detail.sourceLabel ?? '',
    partLabel: detail.partLabel ?? '',
    scene: detail.scene ?? '',
    difficulty: detail.difficulty,
    published: detail.published,
    sortOrder: detail.sortOrder,
    instructions: detail.instructions ?? '',
    passageText: detail.passageText ?? '',
    audioUrl: detail.audioUrl ?? '',
  }
  attrError.value = ''
  attrFieldErrors.value = {}
  attrOpen.value = true
}

function closeEditMeta(): void {
  if (attrLoading.value) return
  attrOpen.value = false
  attrError.value = ''
  attrFieldErrors.value = {}
}

async function onEditMetaSubmit(value: AdminQuestionSetFormValue): Promise<void> {
  const detail = bankDetail.value
  if (!detail || attrLoading.value) return
  attrLoading.value = true
  attrError.value = ''
  attrFieldErrors.value = {}
  const body: PatchAdminQuestionSetRequest = {
    title: value.title.trim(),
    published: value.published,
    sortOrder: value.sortOrder,
    instructions: value.instructions.trim() || null,
    passageText: value.passageText.trim() || null,
    sourceLabel: value.sourceLabel.trim() || null,
    partLabel: value.partLabel.trim() || null,
    scene: value.scene.trim() || null,
    difficulty: value.difficulty || null,
    audioUrl: value.audioUrl.trim() || null,
  }
  if (value.level) body.level = value.level
  try {
    await patchAdminQuestionSet(detail.id, body)
    attrOpen.value = false
    pageInfo.value = CONTENT_TEXT.bankMetaSaved
    await loadBankSetDetail(detail.id)
    void loadBankSets()
  } catch (error) {
    if (error instanceof ApiClientError && error.code === ERROR_CODES.VALIDATION_ERROR) {
      const fields = mapFieldErrors(error.details)
      if (Object.keys(fields).length > 0) attrFieldErrors.value = fields
      else attrError.value = toErrorMessage(error)
    } else {
      attrError.value = toErrorMessage(error)
    }
  } finally {
    attrLoading.value = false
  }
}
</script>

<template>
  <div class="content-page">
    <p
      v-if="pageError"
      class="content-banner content-banner--error"
      role="alert"
      data-testid="page-error"
    >
      {{ pageError }}
    </p>
    <p
      v-if="pageInfo"
      class="content-banner content-banner--info"
      role="status"
      data-testid="page-info"
    >
      {{ pageInfo }}
    </p>

    <header class="content-head">
      <div class="content-head__text">
        <h1 class="content-head__title">{{ CONTENT_TEXT.pageTitle }}</h1>
        <p class="content-head__subtitle">{{ CONTENT_TEXT.pageSubtitle }}</p>
      </div>
      <AppButton
        type="button"
        class="content-head__primary"
        data-testid="content-head-primary"
        @click="openCreateDialog"
      >
        {{ activeTab === 'papers' ? CONTENT_TEXT.newPaper : CONTENT_TEXT.newQuestionSet }}
      </AppButton>
    </header>

    <div class="content-tabs" role="tablist" aria-label="题库与试卷页签">
      <button
        type="button"
        role="tab"
        class="content-tab"
        :class="{ 'content-tab--active': activeTab === 'papers' }"
        :aria-selected="activeTab === 'papers'"
        data-testid="content-tab-papers"
        @click="switchTab('papers')"
      >
        {{ CONTENT_TEXT.tabPapers }}
      </button>
      <button
        type="button"
        role="tab"
        class="content-tab"
        :class="{ 'content-tab--active': activeTab === 'bank' }"
        :aria-selected="activeTab === 'bank'"
        data-testid="content-tab-bank"
        @click="switchTab('bank')"
      >
        {{ CONTENT_TEXT.tabBank }}
      </button>
    </div>

    <div class="content-body">
      <aside class="content-list" data-testid="content-list">
        <template v-if="activeTab === 'papers'">
          <input
            v-model="paperSearch"
            class="app-field__input content-list__search"
            type="search"
            name="paperSearch"
            :aria-label="CONTENT_TEXT.searchPapers"
            :placeholder="CONTENT_TEXT.searchPapersPlaceholder"
            data-testid="paper-search-input"
            @input="onPaperSearchInput"
          />
          <p v-if="loadingPapers" class="content-list__hint" data-testid="list-loading">
            {{ CONTENT_TEXT.loadingPapers }}
          </p>
          <div v-else-if="paperLoadFailed" class="content-list__empty" data-testid="list-retry">
            <p>{{ CONTENT_TEXT.listLoadFailed }}</p>
            <AppButton
              type="button"
              variant="secondary"
              class="content-list__empty-button"
              data-testid="list-retry-button"
              @click="retryPapers"
            >
              {{ CONTENT_TEXT.retry }}
            </AppButton>
          </div>
          <div v-else-if="papers.length === 0" class="content-list__empty" data-testid="list-empty">
            <p>{{ CONTENT_TEXT.emptyPapers }}</p>
            <AppButton
              type="button"
              class="content-list__empty-button"
              data-testid="list-empty-create"
              @click="openNewPaper"
            >
              {{ CONTENT_TEXT.emptyPapersCreate }}
            </AppButton>
          </div>
          <template v-else>
            <div class="content-list__items">
              <button
                v-for="paper in papers"
                :key="paper.id"
                type="button"
                class="content-list__item"
                :class="{ 'content-list__item--selected': paper.id === selectedPaperId }"
                :aria-current="paper.id === selectedPaperId ? 'true' : undefined"
                data-testid="paper-list-item"
                @click="selectPaper(paper.id)"
              >
                <span class="content-list__title">{{ paper.title }}</span>
                <span class="content-list__meta">{{ paperSummaryLine(paper) }}</span>
              </button>
            </div>
            <div
              v-if="paperTotalPages > 1"
              class="content-pagination"
              data-testid="paper-pagination"
            >
              <AppButton
                type="button"
                variant="secondary"
                class="content-pagination__button"
                :disabled="paperPage <= 1 || loadingPapers"
                data-testid="paper-page-prev"
                @click="changePaperPage(paperPage - 1)"
              >
                {{ CONTENT_TEXT.prevPage }}
              </AppButton>
              <span class="content-pagination__label">
                {{ CONTENT_TEXT.pageLabel(paperPage, paperTotalPages) }}
              </span>
              <AppButton
                type="button"
                variant="secondary"
                class="content-pagination__button"
                :disabled="paperPage >= paperTotalPages || loadingPapers"
                data-testid="paper-page-next"
                @click="changePaperPage(paperPage + 1)"
              >
                {{ CONTENT_TEXT.nextPage }}
              </AppButton>
            </div>
          </template>
        </template>

        <template v-else>
          <input
            v-model="bankSearch"
            class="app-field__input content-list__search"
            type="search"
            name="bankSearch"
            :aria-label="CONTENT_TEXT.searchBank"
            :placeholder="CONTENT_TEXT.searchBankPlaceholder"
            data-testid="bank-search-input"
            @input="onBankSearchInput"
          />
          <p v-if="loadingBank" class="content-list__hint" data-testid="list-loading">
            {{ CONTENT_TEXT.loadingBank }}
          </p>
          <div v-else-if="bankLoadFailed" class="content-list__empty" data-testid="list-retry">
            <p>{{ CONTENT_TEXT.listLoadFailed }}</p>
            <AppButton
              type="button"
              variant="secondary"
              class="content-list__empty-button"
              data-testid="list-retry-button"
              @click="retryBank"
            >
              {{ CONTENT_TEXT.retry }}
            </AppButton>
          </div>
          <div
            v-else-if="bankSets.length === 0"
            class="content-list__empty"
            data-testid="list-empty"
          >
            <p>{{ CONTENT_TEXT.emptyBank }}</p>
            <AppButton
              type="button"
              class="content-list__empty-button"
              data-testid="list-empty-create"
              @click="openNewSet"
            >
              {{ CONTENT_TEXT.emptyBankCreate }}
            </AppButton>
          </div>
          <template v-else>
            <section
              v-for="group in bankGroups"
              :key="group.key"
              class="content-bank-group"
              data-testid="bank-group"
              :data-paper="group.title"
            >
              <p class="content-bank-group__header">
                <span class="content-bank-group__title" data-testid="bank-group-title">
                  {{ group.title }}
                </span>
                <span class="content-bank-group__meta" data-testid="bank-group-meta">
                  {{ CONTENT_TEXT.bankGroupMeta(group.items.length, group.questionCount) }}
                </span>
              </p>
              <div class="content-list__items">
                <button
                  v-for="set in group.items"
                  :key="set.id"
                  type="button"
                  class="content-list__item"
                  :class="{ 'content-list__item--selected': set.id === selectedSetId }"
                  :aria-current="set.id === selectedSetId ? 'true' : undefined"
                  data-testid="bank-list-item"
                  @click="selectBankSet(set.id)"
                >
                  <span class="content-list__title">{{ set.title }}</span>
                  <span class="content-list__meta" data-testid="bank-list-meta">
                    {{ bankSetMeta(set) }}
                  </span>
                </button>
              </div>
            </section>
            <div v-if="bankTotalPages > 1" class="content-pagination" data-testid="bank-pagination">
              <AppButton
                type="button"
                variant="secondary"
                class="content-pagination__button"
                :disabled="bankPage <= 1 || loadingBank"
                data-testid="bank-page-prev"
                @click="changeBankPage(bankPage - 1)"
              >
                {{ CONTENT_TEXT.prevPage }}
              </AppButton>
              <span class="content-pagination__label">
                {{ CONTENT_TEXT.pageLabel(bankPage, bankTotalPages) }}
              </span>
              <AppButton
                type="button"
                variant="secondary"
                class="content-pagination__button"
                :disabled="bankPage >= bankTotalPages || loadingBank"
                data-testid="bank-page-next"
                @click="changeBankPage(bankPage + 1)"
              >
                {{ CONTENT_TEXT.nextPage }}
              </AppButton>
            </div>
          </template>
        </template>
      </aside>

      <section class="content-detail" data-testid="content-detail">
        <div
          v-if="extractNotice"
          class="content-banner content-banner--success content-detail__notice"
          role="status"
          data-testid="extract-success-notice"
        >
          <span>{{ CONTENT_TEXT.extractSuccess(extractNotice.title) }}</span>
          <RouterLink
            class="content-detail__notice-link"
            :to="{ path: ROUTES.ADMIN_CONTENT, query: { tab: 'bank' } }"
            data-testid="extract-success-link"
          >
            {{ CONTENT_TEXT.bankExtractedGo }}
          </RouterLink>
        </div>

        <template v-if="activeTab === 'papers'">
          <p v-if="!selectedPaperId" class="content-detail__empty" data-testid="detail-empty">
            {{ CONTENT_TEXT.emptyDetailPaper }}
          </p>
          <p
            v-else-if="loadingPaperDetail"
            class="content-detail__hint"
            data-testid="detail-loading"
          >
            {{ CONTENT_TEXT.loadingDetail }}
          </p>
          <ContentPaperDetail
            v-else-if="paperDetail"
            :paper="paperDetail"
            :extracting-question-id="extractingQuestionId"
            @save-title="onPaperTitleSave"
            @export-paper="onExportPaper"
            @import-paper="onImportPaper"
            @delete-paper="askDeletePaper"
            @add-part="openAddPart"
            @edit-part="onEditPart"
            @delete-part="askDeletePart"
            @edit-question="openPaperQuestionEdit"
            @extract-question="onExtractQuestion"
            @delete-question="askDeletePaperQuestion"
            @add-question-manual="openPaperQuestionCreate"
            @pick-from-bank="openBankPicker"
          />
          <p v-else class="content-detail__empty" data-testid="detail-empty">
            {{ CONTENT_TEXT.emptyDetailPaper }}
          </p>
        </template>

        <template v-else>
          <p v-if="!selectedSetId" class="content-detail__empty" data-testid="detail-empty">
            {{ CONTENT_TEXT.emptyDetailBank }}
          </p>
          <p
            v-else-if="loadingBankDetail"
            class="content-detail__hint"
            data-testid="detail-loading"
          >
            {{ CONTENT_TEXT.loadingDetail }}
          </p>
          <ContentBankDetail
            v-else-if="bankDetail"
            :detail="bankDetail"
            :questions="bankQuestions"
            @edit-meta="openEditMeta"
            @delete-set="askDeleteBankSet"
            @edit-question="openBankQuestionEdit"
            @delete-question="askDeleteBankQuestion"
            @add-question="openBankQuestionCreate"
          />
          <p v-else class="content-detail__empty" data-testid="detail-empty">
            {{ CONTENT_TEXT.emptyDetailBank }}
          </p>
        </template>
      </section>
    </div>

    <ContentNewPaperDialog
      :open="newPaperOpen"
      :loading="newPaperLoading"
      :error="newPaperError"
      @close="closeNewPaper"
      @submit="onNewPaperSubmit"
    />
    <ContentNewQuestionSetDialog
      :open="newSetOpen"
      :loading="newSetLoading"
      :error="newSetError"
      @close="closeNewSet"
      @submit="onNewSetSubmit"
    />
    <ContentAddPartDialog
      :open="addPartOpen"
      :existing-parts="paperDetail?.parts ?? []"
      :loading="addPartLoading"
      :error="addPartError"
      @close="closeAddPart"
      @submit="onAddPartSubmit"
    />
    <ContentBankQuestionPickerDialog
      :open="pickerOpen"
      :paper-id="pickerPaperId"
      :part-id="pickerPartId"
      @close="closeBankPicker"
      @added="onBankQuestionsAdded"
    />
    <QuestionEditorDialog
      :open="editorOpen"
      :initial="editorInitial"
      :next-number="editorNextNumber"
      :loading="editorLoading"
      :error="editorError"
      :mode="editorMode"
      @close="closeEditor"
      @submit="onEditorSubmit"
    />
    <AdminQuestionSetFormDialog
      :open="attrOpen"
      mode="edit"
      :initial="attrInitial"
      :loading="attrLoading"
      :error="attrError"
      :field-errors="attrFieldErrors"
      @close="closeEditMeta"
      @submit="onEditMetaSubmit"
    />
    <AppConfirmDialog
      :open="confirmOpen"
      :title="confirmTitle"
      :description="confirmDescription"
      :confirm-text="CONTENT_TEXT.confirmDeleteOk"
      :cancel-text="CONTENT_TEXT.confirmCancel"
      :loading="confirmLoading"
      :error="confirmError"
      @confirm="confirmDelete"
      @cancel="cancelConfirm"
    />
  </div>
</template>

<style scoped>
.content-page {
  display: grid;
  gap: var(--space-4);
  width: min(100%, 1440px);
  margin: 0 auto;
  padding: var(--space-5);
}

.content-banner {
  margin: 0;
  padding: var(--space-2) var(--space-3);
  border-radius: var(--radius-sm);
  font-size: 13px;
  line-height: 1.6;
}

.content-banner--error {
  background: var(--color-danger-soft);
  border: 1px solid var(--color-danger-border);
  color: var(--color-danger);
}

.content-banner--info {
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  color: var(--color-text-muted);
}

.content-banner--success {
  background: var(--color-success-soft);
  border: 1px solid var(--color-success-border);
  color: var(--color-success);
}

.content-head {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: flex-start;
  justify-content: space-between;
}

.content-head__text {
  display: grid;
  gap: var(--space-1);
  min-width: 0;
}

.content-head__title {
  margin: 0;
  font-size: 1.4rem;
  line-height: 1.3;
}

.content-head__subtitle {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 13px;
  line-height: 1.6;
}

.content-head__primary {
  width: auto;
  min-height: 36px;
  padding: 0 16px;
  font-size: 14px;
}

.content-tabs {
  display: flex;
  gap: var(--space-4);
  border-bottom: 1px solid var(--color-border);
}

.content-tab {
  padding: var(--space-2) var(--space-1);
  color: var(--color-text-muted);
  font-size: 14px;
  font-weight: 600;
  background: none;
  border: none;
  border-bottom: 2px solid transparent;
  cursor: pointer;
}

.content-tab:hover {
  color: var(--color-primary);
}

.content-tab--active {
  color: var(--color-primary);
  border-bottom-color: var(--color-primary);
}

.content-body {
  display: grid;
  grid-template-columns: 320px minmax(0, 1fr);
  gap: 20px;
  align-items: start;
  min-height: calc(100vh - 200px);
}

.content-list {
  position: sticky;
  top: var(--space-4);
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  max-height: calc(100vh - 200px);
  padding: 16px;
  overflow-y: auto;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 12px;
}

.content-list__search {
  flex: none;
}

.content-list__hint {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 13px;
}

.content-list__items {
  display: grid;
  gap: var(--space-2);
}

.content-bank-group {
  display: grid;
  gap: var(--space-2);
}

.content-bank-group__header {
  display: flex;
  gap: 8px;
  align-items: baseline;
  justify-content: space-between;
  margin: 0;
  padding-bottom: 4px;
  border-bottom: 1px solid var(--color-border);
}

.content-bank-group__title {
  overflow: hidden;
  color: var(--color-text);
  font-size: 13px;
  font-weight: 700;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.content-bank-group__meta {
  flex: none;
  color: var(--color-text-subtle);
  font-size: 12px;
}

.content-list__item {
  display: grid;
  gap: 2px;
  width: 100%;
  padding: var(--space-2) var(--space-3);
  text-align: left;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-left: 3px solid transparent;
  border-radius: 10px;
  cursor: pointer;
}

.content-list__item:hover {
  background: var(--color-primary-soft);
}

.content-list__item--selected {
  background: var(--color-primary-soft);
  border-left-color: var(--color-primary);
}

.content-list__title {
  overflow: hidden;
  color: var(--color-text);
  font-size: 14px;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.content-list__meta {
  overflow: hidden;
  color: var(--color-text-muted);
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.content-list__empty {
  display: grid;
  gap: var(--space-2);
  justify-items: start;
  padding: var(--space-4);
  background: var(--color-surface-muted);
  border: 1px dashed var(--color-border);
  border-radius: 12px;
}

.content-list__empty p {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 13px;
  line-height: 1.6;
}

.content-list__empty-button {
  width: auto;
  min-height: 32px;
  padding: 0.25rem 0.7rem;
  font-size: 13px;
}

.content-pagination {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: center;
  justify-content: space-between;
}

.content-pagination__button {
  width: auto;
  min-height: 32px;
  padding: 0.25rem 0.6rem;
  font-size: 13px;
}

.content-pagination__label {
  color: var(--color-text-muted);
  font-size: 12px;
}

.content-detail {
  width: min(100%, 960px);
  min-width: 0;
}

.content-detail__notice {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: center;
  justify-content: space-between;
  margin-bottom: var(--space-3);
}

.content-detail__notice-link {
  color: var(--color-primary);
  font-weight: 600;
  text-decoration: underline;
}

.content-detail__empty,
.content-detail__hint {
  margin: 0;
  padding: var(--space-8) var(--space-4);
  color: var(--color-text-muted);
  font-size: 14px;
  text-align: center;
  background: var(--color-surface);
  border: 1px dashed var(--color-border);
  border-radius: 12px;
}

@media (max-width: 1023px) {
  .content-page {
    padding: var(--space-4);
  }

  .content-body {
    grid-template-columns: minmax(0, 1fr);
    min-height: 0;
  }

  .content-list {
    position: static;
    max-height: none;
  }

  .content-list__items {
    display: flex;
    gap: var(--space-2);
    padding-bottom: var(--space-1);
    overflow-x: auto;
  }

  .content-list__item {
    flex: 0 0 auto;
    min-width: 180px;
    max-width: 240px;
  }

  .content-detail {
    width: 100%;
  }
}
</style>
