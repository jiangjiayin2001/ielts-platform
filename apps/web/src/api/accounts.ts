import { request } from './http'
import type {
  AccountRole,
  AccountSessionsRevokedData,
  AccountStatus,
  AdminAccountCreatedData,
  AdminAccountItem,
  AdminAccountListData,
  ChangePasswordRequest,
  PasswordChangedData,
} from './types'

const ADMIN_ACCOUNTS_PATH = '/v1/admin/accounts'

export interface AccountListParams {
  role?: AccountRole
  status?: AccountStatus[]
  keyword?: string
  page?: number
  pageSize?: number
}

function accountPath(userId: string): string {
  return `${ADMIN_ACCOUNTS_PATH}/${encodeURIComponent(userId)}`
}

/** 管理员账号管理接口，路径与字段严格对齐 contracts/openapi/platform.yaml 的 AdminAccount tag。 */
export async function listAccounts(params: AccountListParams = {}): Promise<AdminAccountListData> {
  const search = new URLSearchParams()
  if (params.role) search.set('role', params.role)
  const statuses = params.status ?? []
  if (statuses.length > 0) search.set('status', statuses.join(','))
  const keyword = params.keyword?.trim()
  if (keyword) search.set('keyword', keyword)
  if (params.page !== undefined) search.set('page', String(params.page))
  if (params.pageSize !== undefined) search.set('pageSize', String(params.pageSize))
  const query = search.toString()
  const envelope = await request<AdminAccountListData>(
    `${ADMIN_ACCOUNTS_PATH}${query ? `?${query}` : ''}`,
    { method: 'GET' },
  )
  return envelope.data
}

export async function getAccount(userId: string): Promise<AdminAccountItem> {
  const envelope = await request<AdminAccountItem>(accountPath(userId), { method: 'GET' })
  return envelope.data
}

export async function createAccount(body: {
  email: string
  displayName: string
  role: AccountRole
}): Promise<AdminAccountCreatedData> {
  const envelope = await request<AdminAccountCreatedData>(ADMIN_ACCOUNTS_PATH, {
    method: 'POST',
    body,
  })
  return envelope.data
}

export async function updateAccountStatus(
  userId: string,
  status: 'ACTIVE' | 'DISABLED',
): Promise<AdminAccountItem> {
  const envelope = await request<AdminAccountItem>(`${accountPath(userId)}/status`, {
    method: 'PATCH',
    body: { status },
  })
  return envelope.data
}

export async function updateAccountRole(
  userId: string,
  role: AccountRole,
): Promise<AdminAccountItem> {
  const envelope = await request<AdminAccountItem>(`${accountPath(userId)}/role`, {
    method: 'PATCH',
    body: { role },
  })
  return envelope.data
}

export async function resetAccountPassword(userId: string): Promise<AdminAccountCreatedData> {
  const envelope = await request<AdminAccountCreatedData>(`${accountPath(userId)}/reset-password`, {
    method: 'POST',
  })
  return envelope.data
}

export async function revokeAccountSessions(userId: string): Promise<AccountSessionsRevokedData> {
  const envelope = await request<AccountSessionsRevokedData>(
    `${accountPath(userId)}/sessions/revoke`,
    { method: 'POST' },
  )
  return envelope.data
}

/** POST /api/v1/me/password：当前登录用户修改自己的密码。 */
export async function changeMyPassword(body: ChangePasswordRequest): Promise<PasswordChangedData> {
  const envelope = await request<PasswordChangedData>('/v1/me/password', {
    method: 'POST',
    body,
  })
  return envelope.data
}

export const accountsApi = {
  list: listAccounts,
  get: getAccount,
  create: createAccount,
  updateStatus: updateAccountStatus,
  updateRole: updateAccountRole,
  resetPassword: resetAccountPassword,
  revokeSessions: revokeAccountSessions,
  changeMyPassword,
}
