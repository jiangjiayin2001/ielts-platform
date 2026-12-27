<script setup lang="ts">
import { computed, ref, watch } from 'vue'

import { deleteAsset, listAssets, uploadAsset } from '../../api/assets'
import { ApiClientError } from '../../api/http'
import type { AssetItem, PageMeta } from '../../api/types'
import AppButton from '../../components/AppButton.vue'
import AppConfirmDialog from '../../components/AppConfirmDialog.vue'
import { ASSET_ACCEPT, ASSET_TEXT, type UploadableAssetKind } from '../../constants/assets'
import { ERROR_CODES, formatErrorMessage } from '../../constants/errorCodes'
import { validateAssetFile } from '../../utils/assetFile'
import { formatDateTime, formatFileSize } from '../../utils/format'

const PAGE_SIZE = 20

const activeKind = ref<UploadableAssetKind>('AUDIO')
const items = ref<AssetItem[]>([])
const pageMeta = ref<PageMeta>({ page: 0, size: PAGE_SIZE, totalElements: 0, totalPages: 0 })
const page = ref(0)

const isLoading = ref(false)
const loadError = ref('')
const notice = ref('')
const noticeKind = ref<'success' | 'error'>('success')

const uploadInputEl = ref<HTMLInputElement | null>(null)
const uploading = ref(false)
const uploadProgress = ref(0)

const deleteTarget = ref<AssetItem | null>(null)
const deleting = ref(false)
const deleteError = ref('')

const hasNextPage = computed(() => page.value + 1 < pageMeta.value.totalPages)

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

function setNotice(message: string, kind: 'success' | 'error' = 'success'): void {
  notice.value = message
  noticeKind.value = kind
}

async function loadAssets(): Promise<void> {
  isLoading.value = true
  loadError.value = ''
  try {
    const data = await listAssets({
      kind: activeKind.value,
      page: page.value,
      pageSize: PAGE_SIZE,
    })
    items.value = data.items ?? []
    pageMeta.value = data.page ?? {
      page: 0,
      size: PAGE_SIZE,
      totalElements: 0,
      totalPages: 0,
    }
  } catch (error) {
    items.value = []
    loadError.value = toErrorMessage(error)
  } finally {
    isLoading.value = false
  }
}

watch(activeKind, () => {
  page.value = 0
  items.value = []
  notice.value = ''
  void loadAssets()
})

function selectKind(kind: UploadableAssetKind): void {
  if (activeKind.value === kind) return
  activeKind.value = kind
}

function goPrevPage(): void {
  if (page.value <= 0 || isLoading.value) return
  page.value -= 1
  void loadAssets()
}

function goNextPage(): void {
  if (!hasNextPage.value || isLoading.value) return
  page.value += 1
  void loadAssets()
}

function triggerUpload(): void {
  if (uploading.value) return
  uploadInputEl.value?.click()
}

async function onUploadChange(event: Event): Promise<void> {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file || uploading.value) return
  const validation = validateAssetFile(file, activeKind.value)
  if (validation) {
    setNotice(validation, 'error')
    return
  }
  uploading.value = true
  uploadProgress.value = 0
  notice.value = ''
  try {
    const asset = await uploadAsset(file, activeKind.value, (percent) => {
      uploadProgress.value = percent
    })
    if (asset.assetId) {
      setNotice(ASSET_TEXT.uploadedNotice, 'success')
      page.value = 0
      await loadAssets()
    }
  } catch (error) {
    setNotice(toErrorMessage(error), 'error')
  } finally {
    uploading.value = false
  }
}

async function copyUrl(url: string): Promise<void> {
  try {
    if (!navigator.clipboard?.writeText) throw new Error('clipboard unavailable')
    await navigator.clipboard.writeText(url)
    setNotice(ASSET_TEXT.copiedNotice, 'success')
  } catch {
    setNotice(ASSET_TEXT.copyFailed, 'error')
  }
}

function openDeleteDialog(item: AssetItem): void {
  deleteError.value = ''
  deleteTarget.value = item
}

function closeDeleteDialog(): void {
  if (deleting.value) return
  deleteTarget.value = null
  deleteError.value = ''
}

async function confirmDelete(): Promise<void> {
  const target = deleteTarget.value
  if (!target || deleting.value) return
  deleting.value = true
  deleteError.value = ''
  try {
    await deleteAsset(target.assetId)
    deleteTarget.value = null
    setNotice(ASSET_TEXT.deletedNotice, 'success')
    await loadAssets()
  } catch (error) {
    deleteError.value = toErrorMessage(error)
  } finally {
    deleting.value = false
  }
}

void loadAssets()
</script>

<template>
  <main class="admin-page">
    <header class="admin-page__header">
      <div>
        <p class="auth-eyebrow">管理后台</p>
        <h1 class="auth-title">{{ ASSET_TEXT.pageTitle }}</h1>
        <p class="admin-page__subtitle">{{ ASSET_TEXT.pageSubtitle }}</p>
      </div>
      <div class="admin-page__actions">
        <input
          ref="uploadInputEl"
          class="visually-hidden"
          type="file"
          :accept="ASSET_ACCEPT[activeKind]"
          tabindex="-1"
          aria-hidden="true"
          data-testid="asset-upload-input"
          @change="onUploadChange"
        />
        <AppButton
          type="button"
          data-testid="asset-upload-button"
          :loading="uploading"
          :disabled="uploading"
          @click="triggerUpload"
        >
          {{ uploading ? ASSET_TEXT.uploading(uploadProgress) : ASSET_TEXT.uploadButton }}
        </AppButton>
      </div>
    </header>

    <div
      v-if="notice"
      class="page-notice"
      :class="`page-notice--${noticeKind}`"
      :role="noticeKind === 'error' ? 'alert' : 'status'"
      data-testid="asset-notice"
    >
      {{ notice }}
    </div>

    <section class="admin-card" aria-label="素材列表">
      <div class="asset-tabs" role="tablist">
        <button
          type="button"
          role="tab"
          class="asset-tab"
          :class="{ 'asset-tab--active': activeKind === 'AUDIO' }"
          :aria-selected="activeKind === 'AUDIO'"
          data-testid="asset-tab-audio"
          @click="selectKind('AUDIO')"
        >
          {{ ASSET_TEXT.tabAudio }}
        </button>
        <button
          type="button"
          role="tab"
          class="asset-tab"
          :class="{ 'asset-tab--active': activeKind === 'IMAGE' }"
          :aria-selected="activeKind === 'IMAGE'"
          data-testid="asset-tab-image"
          @click="selectKind('IMAGE')"
        >
          {{ ASSET_TEXT.tabImage }}
        </button>
      </div>

      <div v-if="isLoading" class="state-block" role="status" data-testid="asset-loading">
        {{ ASSET_TEXT.loading }}
      </div>

      <div
        v-else-if="loadError"
        class="state-block state-block--error"
        role="alert"
        data-testid="asset-list-error"
      >
        <span>{{ loadError }}</span>
        <AppButton
          type="button"
          variant="secondary"
          class="inline-button"
          data-testid="asset-list-retry"
          @click="loadAssets"
        >
          {{ ASSET_TEXT.retry }}
        </AppButton>
      </div>

      <div v-else-if="items.length === 0" class="state-block" data-testid="asset-empty">
        <p class="state-block__text">{{ ASSET_TEXT.empty }}</p>
      </div>

      <template v-else>
        <div class="table-wrapper">
          <table class="data-table" data-testid="asset-table">
            <thead>
              <tr>
                <th scope="col">{{ ASSET_TEXT.columnName }}</th>
                <th scope="col">
                  {{ activeKind === 'AUDIO' ? ASSET_TEXT.playLabel : ASSET_TEXT.previewLabel }}
                </th>
                <th scope="col">{{ ASSET_TEXT.columnSize }}</th>
                <th scope="col">{{ ASSET_TEXT.columnCreatedAt }}</th>
                <th scope="col">{{ ASSET_TEXT.columnActions }}</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in items" :key="item.assetId" data-testid="asset-row">
                <td data-testid="asset-original-name">{{ item.originalName }}</td>
                <td data-testid="asset-preview">
                  <audio
                    v-if="item.kind === 'AUDIO'"
                    :src="item.url"
                    controls
                    preload="none"
                    class="asset-audio"
                    :aria-label="ASSET_TEXT.playLabel"
                  />
                  <img v-else :src="item.url" :alt="item.originalName" class="asset-image" />
                </td>
                <td data-testid="asset-size">{{ formatFileSize(item.sizeBytes) }}</td>
                <td data-testid="asset-created-at">{{ formatDateTime(item.createdAt) }}</td>
                <td>
                  <div class="row-actions">
                    <button
                      type="button"
                      class="table-action"
                      data-testid="asset-copy-button"
                      @click="copyUrl(item.url)"
                    >
                      {{ ASSET_TEXT.copyUrl }}
                    </button>
                    <button
                      type="button"
                      class="table-action table-action--danger"
                      data-testid="asset-delete-button"
                      @click="openDeleteDialog(item)"
                    >
                      {{ ASSET_TEXT.removeButton }}
                    </button>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <div v-if="pageMeta.totalPages > 1" class="pager" data-testid="asset-pager">
          <AppButton
            type="button"
            variant="secondary"
            class="inline-button"
            data-testid="asset-prev-page"
            :disabled="page <= 0 || isLoading"
            @click="goPrevPage"
          >
            上一页
          </AppButton>
          <span class="pager__label">{{ page + 1 }} / {{ pageMeta.totalPages }}</span>
          <AppButton
            type="button"
            variant="secondary"
            class="inline-button"
            data-testid="asset-next-page"
            :disabled="!hasNextPage || isLoading"
            @click="goNextPage"
          >
            下一页
          </AppButton>
        </div>
      </template>
    </section>

    <AppConfirmDialog
      :open="deleteTarget !== null"
      :title="ASSET_TEXT.deleteDialogTitle"
      :description="ASSET_TEXT.deleteDialogDescription"
      :confirm-text="ASSET_TEXT.deleteConfirm"
      :cancel-text="ASSET_TEXT.deleteCancel"
      :loading="deleting"
      :error="deleteError"
      @confirm="confirmDelete"
      @cancel="closeDeleteDialog"
    />
  </main>
</template>

<style scoped>
.admin-page {
  display: grid;
  gap: 1.25rem;
  width: min(100%, 76rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
}

.admin-page__header {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: flex-end;
  justify-content: space-between;
}

.admin-page__subtitle {
  margin: 0.5rem 0 0;
  color: var(--color-text-muted);
  font-size: 0.94rem;
}

.admin-page__actions {
  display: flex;
  gap: 0.6rem;
}

.visually-hidden {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip: rect(0 0 0 0);
  white-space: nowrap;
}

.admin-card {
  min-width: 0;
  max-width: 100%;
  padding: clamp(1rem, 2.5vw, 1.5rem);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}

.asset-tabs {
  display: flex;
  gap: 0.5rem;
  margin-bottom: 1rem;
}

.asset-tab {
  padding: 0.45rem 1rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  color: var(--color-text-muted);
  font-size: 0.9rem;
  font-weight: 600;
  cursor: pointer;
}

.asset-tab--active {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: #ffffff;
}

.page-notice {
  margin: 0;
  padding: 0.75rem 0.9rem;
  background: var(--color-success-soft);
  border: 1px solid var(--color-success-border);
  border-radius: var(--radius-sm);
  color: var(--color-success);
  font-size: 0.92rem;
}

.page-notice--error {
  background: var(--color-danger-soft);
  border-color: var(--color-danger-border);
  color: var(--color-danger);
}

.state-block {
  display: grid;
  gap: 0.9rem;
  justify-items: center;
  padding: 2.5rem 1rem;
  color: var(--color-text-muted);
  text-align: center;
}

.state-block--error {
  color: var(--color-danger);
}

.state-block__text {
  margin: 0;
}

.inline-button {
  width: auto;
  padding: 0.55rem 1.15rem;
}

.table-wrapper {
  width: 100%;
  max-width: 100%;
  min-width: 0;
  overflow-x: auto;
}

.data-table {
  width: 100%;
  min-width: 720px;
  border-collapse: separate;
  border-spacing: 0;
  font-size: 0.93rem;
}

.data-table th,
.data-table td {
  padding: 0.75rem 0.6rem;
  border-bottom: 1px solid var(--color-border);
  text-align: left;
  vertical-align: middle;
}

.data-table th {
  color: var(--color-text-subtle);
  font-size: 0.85rem;
  font-weight: 600;
  white-space: nowrap;
}

.asset-audio {
  width: 14rem;
  max-width: 100%;
}

.asset-image {
  width: 5rem;
  height: 4rem;
  object-fit: cover;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
}

.row-actions {
  display: flex;
  gap: 0.65rem;
  align-items: center;
}

.table-action {
  padding: 0;
  background: transparent;
  border: 0;
  color: var(--color-primary);
  font-size: 0.9rem;
  font-weight: 600;
  white-space: nowrap;
  cursor: pointer;
}

.table-action--danger {
  color: var(--color-danger);
}

.pager {
  display: flex;
  gap: 0.75rem;
  align-items: center;
  justify-content: flex-end;
  margin-top: 0.9rem;
}

.pager__label {
  color: var(--color-text-subtle);
  font-size: 0.86rem;
}
</style>
