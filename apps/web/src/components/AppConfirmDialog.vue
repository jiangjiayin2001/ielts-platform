<script setup lang="ts">
import AppButton from './AppButton.vue'

withDefaults(
  defineProps<{
    open: boolean
    title: string
    description?: string
    confirmText?: string
    cancelText?: string
    loading?: boolean
    error?: string
  }>(),
  {
    description: '',
    confirmText: '确认',
    cancelText: '取消',
    loading: false,
    error: '',
  },
)

const emit = defineEmits<{ confirm: []; cancel: [] }>()
</script>

<template>
  <div v-if="open" class="dialog-backdrop" data-testid="confirm-dialog">
    <div
      class="dialog-panel"
      role="dialog"
      aria-modal="true"
      aria-labelledby="confirm-dialog-title"
    >
      <h2 id="confirm-dialog-title" class="dialog-title">{{ title }}</h2>
      <p v-if="description" class="dialog-description">{{ description }}</p>
      <p v-if="error" class="dialog-error" role="alert" data-testid="confirm-dialog-error">
        {{ error }}
      </p>
      <div class="dialog-actions">
        <AppButton
          type="button"
          variant="secondary"
          data-testid="confirm-dialog-cancel"
          :disabled="loading"
          @click="emit('cancel')"
        >
          {{ cancelText }}
        </AppButton>
        <AppButton
          type="button"
          data-testid="confirm-dialog-confirm"
          :loading="loading"
          @click="emit('confirm')"
        >
          {{ confirmText }}
        </AppButton>
      </div>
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
  background: rgba(15, 23, 42, 0.45);
  place-items: center;
}

.dialog-panel {
  width: min(100%, 26rem);
  padding: 1.5rem;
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
  margin: 0.65rem 0 0;
  color: var(--color-text-muted);
  font-size: 0.92rem;
  line-height: 1.6;
}

.dialog-error {
  margin: 0.75rem 0 0;
  padding: 0.65rem 0.8rem;
  background: var(--color-danger-soft);
  border: 1px solid var(--color-danger-border);
  border-radius: var(--radius-sm);
  color: var(--color-danger);
  font-size: 0.88rem;
  line-height: 1.5;
}

.dialog-actions {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.75rem;
  margin-top: 1.25rem;
}
</style>
