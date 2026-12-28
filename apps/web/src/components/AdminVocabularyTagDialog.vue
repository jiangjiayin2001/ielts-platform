<script setup lang="ts">
import { ref, watch } from 'vue'

import { ApiClientError } from '../api/http'
import type { AdminVocabularyTag } from '../api/types'
import {
  createAdminVocabularyTag,
  deleteAdminVocabularyTag,
  listAdminVocabularyTags,
  renameAdminVocabularyTag,
} from '../api/vocabulary'
import { ADMIN_VOCAB_TAG_NAME_MAX_LENGTH, ADMIN_VOCAB_TEXT } from '../constants/vocabularyAdmin'
import { ERROR_CODES, formatErrorMessage } from '../constants/errorCodes'
import AppButton from './AppButton.vue'
import AppConfirmDialog from './AppConfirmDialog.vue'

/**
 * 标签管理：管理员在这里新建 / 改名 / 删除标签。
 * 标签是词库筛选与学习卡片上显示的归类，不再写死在前端。
 */
const props = withDefaults(defineProps<{ open: boolean }>(), { open: false })
const emit = defineEmits<{ close: []; changed: [] }>()

const tags = ref<AdminVocabularyTag[]>([])
const isLoading = ref(false)
const isSaving = ref(false)
const errorMessage = ref('')
const notice = ref('')
const newTagName = ref('')
const editingTagId = ref('')
const editingName = ref('')
const deleteTarget = ref<AdminVocabularyTag | null>(null)

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

async function loadTags(): Promise<void> {
  isLoading.value = true
  errorMessage.value = ''
  try {
    const data = await listAdminVocabularyTags()
    tags.value = data.items ?? []
  } catch (error) {
    errorMessage.value = toErrorMessage(error)
  } finally {
    isLoading.value = false
  }
}

async function onCreate(): Promise<void> {
  const name = newTagName.value.trim()
  if (!name || isSaving.value) return
  if (name.length > ADMIN_VOCAB_TAG_NAME_MAX_LENGTH) {
    errorMessage.value = ADMIN_VOCAB_TEXT.tagNameTooLong
    return
  }
  isSaving.value = true
  errorMessage.value = ''
  try {
    await createAdminVocabularyTag(name)
    newTagName.value = ''
    notice.value = ADMIN_VOCAB_TEXT.tagsDialogCreated
    await loadTags()
    emit('changed')
  } catch (error) {
    errorMessage.value = toErrorMessage(error)
  } finally {
    isSaving.value = false
  }
}

function startRename(tag: AdminVocabularyTag): void {
  editingTagId.value = tag.tagId
  editingName.value = tag.name
  errorMessage.value = ''
}

function cancelRename(): void {
  editingTagId.value = ''
  editingName.value = ''
}

async function submitRename(): Promise<void> {
  const name = editingName.value.trim()
  if (!editingTagId.value || !name || isSaving.value) return
  if (name.length > ADMIN_VOCAB_TAG_NAME_MAX_LENGTH) {
    errorMessage.value = ADMIN_VOCAB_TEXT.tagNameTooLong
    return
  }
  isSaving.value = true
  errorMessage.value = ''
  try {
    await renameAdminVocabularyTag(editingTagId.value, name)
    cancelRename()
    notice.value = ADMIN_VOCAB_TEXT.tagsDialogRenamed
    await loadTags()
    emit('changed')
  } catch (error) {
    errorMessage.value = toErrorMessage(error)
  } finally {
    isSaving.value = false
  }
}

async function confirmDelete(): Promise<void> {
  const target = deleteTarget.value
  if (!target || isSaving.value) return
  isSaving.value = true
  errorMessage.value = ''
  try {
    await deleteAdminVocabularyTag(target.tagId)
    deleteTarget.value = null
    notice.value = ADMIN_VOCAB_TEXT.tagsDialogDeleted
    await loadTags()
    emit('changed')
  } catch (error) {
    errorMessage.value = toErrorMessage(error)
  } finally {
    isSaving.value = false
  }
}

watch(
  () => props.open,
  (open) => {
    if (!open) return
    notice.value = ''
    errorMessage.value = ''
    newTagName.value = ''
    cancelRename()
    void loadTags()
  },
  { immediate: true },
)
</script>

<template>
  <div v-if="open" class="dialog-backdrop" data-testid="vocab-tag-dialog">
    <div class="dialog-panel" role="dialog" aria-modal="true" aria-labelledby="vocab-tag-title">
      <h2 id="vocab-tag-title" class="dialog-title">{{ ADMIN_VOCAB_TEXT.tagsDialogTitle }}</h2>
      <p class="dialog-description">{{ ADMIN_VOCAB_TEXT.tagsDialogDescription }}</p>

      <div class="tag-create">
        <input
          v-model="newTagName"
          class="app-field__input"
          type="text"
          name="newTag"
          :maxlength="ADMIN_VOCAB_TAG_NAME_MAX_LENGTH"
          :placeholder="ADMIN_VOCAB_TEXT.tagsDialogCreatePlaceholder"
          data-testid="tag-create-input"
          @keyup.enter.prevent="onCreate"
        />
        <AppButton
          type="button"
          class="tag-create__button"
          :loading="isSaving"
          data-testid="tag-create-submit"
          @click="onCreate"
        >
          {{ ADMIN_VOCAB_TEXT.tagsDialogCreate }}
        </AppButton>
      </div>

      <p v-if="errorMessage" class="form-alert" role="alert" data-testid="tag-dialog-error">
        {{ errorMessage }}
      </p>
      <p v-if="notice" class="tag-notice" role="status" data-testid="tag-dialog-notice">
        {{ notice }}
      </p>

      <div v-if="isLoading" class="tag-empty" role="status">正在加载标签…</div>
      <div v-else-if="tags.length === 0" class="tag-empty" data-testid="tag-dialog-empty">
        {{ ADMIN_VOCAB_TEXT.tagsDialogEmpty }}
      </div>

      <ul v-else class="tag-list" data-testid="tag-list">
        <li
          v-for="tag in tags"
          :key="tag.tagId"
          class="tag-row"
          :data-testid="`tag-row-${tag.tagId}`"
        >
          <template v-if="editingTagId === tag.tagId">
            <input
              v-model="editingName"
              class="app-field__input tag-row__input"
              type="text"
              :maxlength="ADMIN_VOCAB_TAG_NAME_MAX_LENGTH"
              data-testid="tag-rename-input"
              @keyup.enter.prevent="submitRename"
            />
            <div class="tag-row__actions">
              <button
                type="button"
                class="table-action"
                data-testid="tag-rename-save"
                @click="submitRename"
              >
                {{ ADMIN_VOCAB_TEXT.tagsDialogSave }}
              </button>
              <button type="button" class="table-action" @click="cancelRename">
                {{ ADMIN_VOCAB_TEXT.tagsDialogCancel }}
              </button>
            </div>
          </template>
          <template v-else>
            <span class="tag-row__name">
              {{ tag.name }}
              <span v-if="tag.builtIn" class="tag-row__badge">
                {{ ADMIN_VOCAB_TEXT.tagsDialogBuiltInHint }}
              </span>
            </span>
            <span class="tag-row__count">{{
              ADMIN_VOCAB_TEXT.tagsDialogWordCount(tag.wordCount)
            }}</span>
            <div class="tag-row__actions">
              <button
                type="button"
                class="table-action"
                data-testid="tag-rename-button"
                @click="startRename(tag)"
              >
                {{ ADMIN_VOCAB_TEXT.tagsDialogRename }}
              </button>
              <button
                type="button"
                class="table-action table-action--danger"
                data-testid="tag-delete-button"
                @click="deleteTarget = tag"
              >
                {{ ADMIN_VOCAB_TEXT.tagsDialogDelete }}
              </button>
            </div>
          </template>
        </li>
      </ul>

      <div class="dialog-actions">
        <AppButton
          type="button"
          variant="secondary"
          data-testid="tag-dialog-close"
          @click="emit('close')"
        >
          {{ ADMIN_VOCAB_TEXT.tagsDialogClose }}
        </AppButton>
      </div>

      <AppConfirmDialog
        :open="deleteTarget !== null"
        :title="`确定删除标签「${deleteTarget?.name ?? ''}」？`"
        description="删除后这个标签会从所有单词上移除，单词本身不受影响。"
        :confirm-text="ADMIN_VOCAB_TEXT.tagsDialogDelete"
        :cancel-text="ADMIN_VOCAB_TEXT.tagsDialogCancel"
        :loading="isSaving"
        @confirm="confirmDelete"
        @cancel="deleteTarget = null"
      />
    </div>
  </div>
</template>

<style scoped>
.dialog-backdrop {
  position: fixed;
  inset: 0;
  z-index: 40;
  display: grid;
  padding: 1rem;
  background: var(--color-backdrop);
  place-items: center;
}

.dialog-panel {
  display: grid;
  gap: 0.85rem;
  width: min(100%, 34rem);
  max-height: 90vh;
  padding: 1.5rem;
  overflow-y: auto;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}

.dialog-title {
  margin: 0;
  font-size: 1.15rem;
}

.dialog-description {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.92rem;
  line-height: 1.6;
}

.tag-create {
  display: flex;
  gap: 0.5rem;
}

.tag-create__button {
  flex: 0 0 auto;
  width: auto;
  padding: 0.5rem 1.1rem;
}

.tag-notice {
  margin: 0;
  color: var(--color-success);
  font-size: 0.85rem;
  font-weight: 600;
}

.tag-empty {
  padding: 1.25rem 0;
  color: var(--color-text-subtle);
  font-size: 0.9rem;
  text-align: center;
}

.tag-list {
  display: grid;
  gap: 0.4rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.tag-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto auto;
  gap: 0.6rem;
  align-items: center;
  padding: 0.5rem 0.65rem;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
}

.tag-row__name {
  display: flex;
  gap: 0.4rem;
  align-items: center;
  min-width: 0;
  font-size: 0.92rem;
  font-weight: 600;
}

.tag-row__badge {
  padding: 0.05rem 0.4rem;
  color: var(--color-text-subtle);
  background: var(--color-surface-muted);
  border-radius: 999px;
  font-size: 0.7rem;
  font-weight: 600;
}

.tag-row__count {
  color: var(--color-text-subtle);
  font-size: 0.8rem;
  white-space: nowrap;
}

.tag-row__actions {
  display: flex;
  gap: 0.6rem;
  align-items: center;
}

.tag-row__input {
  min-width: 0;
}

.table-action {
  padding: 0;
  color: var(--color-primary);
  background: transparent;
  border: 0;
  font-size: 0.86rem;
  font-weight: 600;
  cursor: pointer;
}

.table-action--danger {
  color: var(--color-danger);
}

.dialog-actions {
  display: flex;
  justify-content: flex-end;
  margin-top: 0.35rem;
}
</style>
