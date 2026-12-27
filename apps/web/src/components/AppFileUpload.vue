<script setup lang="ts">
import { computed, ref, watch } from 'vue'

import { uploadAsset } from '../api/assets'
import { ApiClientError } from '../api/http'
import AppButton from './AppButton.vue'
import { ASSET_ACCEPT, ASSET_TEXT, type UploadableAssetKind } from '../constants/assets'
import { formatFileSize } from '../utils/format'
import { validateAssetFile } from '../utils/assetFile'

const props = withDefaults(
  defineProps<{
    kind: UploadableAssetKind
    modelValue: string
    label?: string
    error?: string
    /** false 时隐藏「手动填写地址」折叠区，例如听力 Part 音频只允许上传。 */
    allowManual?: boolean
  }>(),
  {
    label: '',
    error: '',
    allowManual: true,
  },
)

const emit = defineEmits<{
  'update:modelValue': [value: string]
}>()

const inputEl = ref<HTMLInputElement | null>(null)
const internalUrl = ref('')
const fileMeta = ref<{ name: string; size: number | null } | null>(null)
const uploading = ref(false)
const progress = ref(0)
const localError = ref('')
const dragging = ref(false)

watch(
  () => props.modelValue,
  (value) => {
    internalUrl.value = value ?? ''
    if (!value) fileMeta.value = null
  },
  { immediate: true },
)

const accept = computed(() => ASSET_ACCEPT[props.kind])
const shownError = computed(() => localError.value || props.error)
const hint = computed(() => (props.kind === 'AUDIO' ? ASSET_TEXT.audioHint : ASSET_TEXT.imageHint))
const displayName = computed(() => {
  if (fileMeta.value?.name) return fileMeta.value.name
  if (!internalUrl.value) return ''
  const segment = internalUrl.value.split('/').pop() ?? ''
  try {
    return decodeURIComponent(segment)
  } catch {
    return segment
  }
})
const displaySize = computed(() =>
  fileMeta.value?.size !== null && fileMeta.value?.size !== undefined
    ? formatFileSize(fileMeta.value.size)
    : '',
)

function onSelectClick(): void {
  if (uploading.value) return
  inputEl.value?.click()
}

function onDragOver(): void {
  if (!uploading.value) dragging.value = true
}

function onDragLeave(): void {
  dragging.value = false
}

function onDrop(event: DragEvent): void {
  dragging.value = false
  if (uploading.value) return
  const file = event.dataTransfer?.files?.[0]
  if (file) void handleFile(file)
}

function onFileChange(event: Event): void {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (file) void handleFile(file)
}

async function handleFile(file: File): Promise<void> {
  localError.value = ''
  const validation = validateAssetFile(file, props.kind)
  if (validation) {
    localError.value = validation
    return
  }
  uploading.value = true
  progress.value = 0
  try {
    const asset = await uploadAsset(file, props.kind, (percent) => {
      progress.value = percent
    })
    fileMeta.value = { name: asset.originalName, size: asset.sizeBytes }
    internalUrl.value = asset.url
    emit('update:modelValue', asset.url)
  } catch (error) {
    localError.value = error instanceof ApiClientError ? error.message : ASSET_TEXT.uploadFailed
  } finally {
    uploading.value = false
  }
}

function onRemove(): void {
  if (uploading.value) return
  internalUrl.value = ''
  fileMeta.value = null
  localError.value = ''
  progress.value = 0
  emit('update:modelValue', '')
}

function onManualInput(event: Event): void {
  const value = (event.target as HTMLInputElement).value
  internalUrl.value = value
  if (!value) fileMeta.value = null
  localError.value = ''
  emit('update:modelValue', value)
}
</script>

<template>
  <div
    class="file-upload"
    :class="{
      'file-upload--invalid': Boolean(shownError),
      'file-upload--dragging': dragging,
    }"
  >
    <label v-if="label" class="app-field__label">{{ label }}</label>
    <input
      ref="inputEl"
      class="file-upload__input"
      type="file"
      :accept="accept"
      tabindex="-1"
      aria-hidden="true"
      data-testid="file-upload-input"
      @change="onFileChange"
    />

    <div
      v-if="uploading"
      class="file-upload__progress"
      role="status"
      data-testid="file-upload-progress"
    >
      <p class="file-upload__progress-text">{{ ASSET_TEXT.uploading(progress) }}</p>
      <div class="file-upload__bar">
        <div class="file-upload__bar-fill" :style="{ width: `${progress}%` }" />
      </div>
    </div>

    <div v-else-if="internalUrl" class="file-upload__success" data-testid="file-upload-success">
      <div class="file-upload__meta">
        <span class="file-upload__name" data-testid="file-upload-filename">{{ displayName }}</span>
        <span v-if="displaySize" class="file-upload__size" data-testid="file-upload-size">
          {{ displaySize }}
        </span>
      </div>

      <div v-if="kind === 'AUDIO'" class="file-upload__preview">
        <span class="file-upload__preview-label">{{ ASSET_TEXT.playLabel }}</span>
        <audio
          :src="internalUrl"
          controls
          preload="metadata"
          class="file-upload__audio"
          data-testid="file-upload-audio"
        />
      </div>
      <div v-else class="file-upload__preview">
        <span class="file-upload__preview-label">{{ ASSET_TEXT.previewLabel }}</span>
        <img
          :src="internalUrl"
          :alt="displayName"
          class="file-upload__image"
          data-testid="file-upload-image"
        />
      </div>

      <div class="file-upload__actions">
        <AppButton
          type="button"
          variant="secondary"
          class="file-upload__action"
          data-testid="file-upload-replace"
          @click="onSelectClick"
        >
          {{ ASSET_TEXT.replaceButton }}
        </AppButton>
        <AppButton
          type="button"
          variant="secondary"
          class="file-upload__action"
          data-testid="file-upload-remove"
          @click="onRemove"
        >
          {{ ASSET_TEXT.removeButton }}
        </AppButton>
      </div>
    </div>

    <button
      v-else
      type="button"
      class="file-upload__dropzone"
      data-testid="file-upload-dropzone"
      @click="onSelectClick"
      @dragover.prevent="onDragOver"
      @dragleave.prevent="onDragLeave"
      @drop.prevent="onDrop"
    >
      <span class="file-upload__drop-hint">{{ ASSET_TEXT.dropHint }}</span>
      <span class="file-upload__drop-sub">{{ hint }}</span>
    </button>

    <details v-if="allowManual" class="file-upload__manual">
      <summary>{{ ASSET_TEXT.manualToggle }}</summary>
      <input
        class="app-field__input"
        type="text"
        name="manualUrl"
        :value="internalUrl"
        :placeholder="ASSET_TEXT.manualPlaceholder"
        data-testid="file-upload-manual-input"
        @input="onManualInput"
      />
    </details>

    <p v-if="shownError" class="app-field__error" role="alert" data-testid="file-upload-error">
      {{ shownError }}
    </p>
  </div>
</template>

<style scoped>
.file-upload {
  display: grid;
  gap: 0.5rem;
}

.file-upload__input {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip: rect(0 0 0 0);
  white-space: nowrap;
}

.file-upload__dropzone {
  display: grid;
  gap: 0.3rem;
  justify-items: center;
  padding: 1.1rem 0.9rem;
  background: var(--color-surface-muted);
  border: 1px dashed var(--color-border-strong);
  border-radius: var(--radius-md);
  color: var(--color-text);
  cursor: pointer;
  transition:
    border-color 0.15s ease,
    background 0.15s ease;
}

.file-upload__dropzone:hover,
.file-upload--dragging .file-upload__dropzone {
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
}

.file-upload--invalid .file-upload__dropzone {
  border-color: var(--color-danger);
}

.file-upload__drop-hint {
  font-size: 0.94rem;
  font-weight: 600;
}

.file-upload__drop-sub {
  color: var(--color-text-muted);
  font-size: 0.82rem;
}

.file-upload__progress {
  display: grid;
  gap: 0.4rem;
  padding: 0.8rem 0.9rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.file-upload__progress-text {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.86rem;
}

.file-upload__bar {
  height: 0.45rem;
  overflow: hidden;
  background: var(--color-border);
  border-radius: 999px;
}

.file-upload__bar-fill {
  height: 100%;
  background: var(--color-primary);
  border-radius: 999px;
  transition: width 0.15s ease;
}

.file-upload__success {
  display: grid;
  gap: 0.65rem;
  padding: 0.85rem 0.9rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.file-upload__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 0.25rem 0.6rem;
  align-items: baseline;
}

.file-upload__name {
  overflow-wrap: anywhere;
  font-size: 0.92rem;
  font-weight: 600;
}

.file-upload__size {
  color: var(--color-text-muted);
  font-size: 0.82rem;
}

.file-upload__preview {
  display: grid;
  gap: 0.35rem;
}

.file-upload__preview-label {
  color: var(--color-text-muted);
  font-size: 0.8rem;
  font-weight: 600;
}

.file-upload__audio {
  width: 100%;
}

.file-upload__image {
  max-width: 100%;
  max-height: 12rem;
  object-fit: contain;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
}

.file-upload__actions {
  display: flex;
  gap: 0.5rem;
}

.file-upload__action {
  width: auto;
  padding: 0.4rem 0.8rem;
  font-size: 0.84rem;
}

.file-upload__manual summary {
  color: var(--color-text-muted);
  font-size: 0.8rem;
  cursor: pointer;
}

.file-upload__manual input {
  margin-top: 0.4rem;
}
</style>
