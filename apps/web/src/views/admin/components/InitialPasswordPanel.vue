<script setup lang="ts">
import { onBeforeUnmount, ref } from 'vue'

import AppButton from '../../../components/AppButton.vue'

const props = withDefaults(
  defineProps<{
    initialPassword: string
    accountHint?: string
  }>(),
  { accountHint: '' },
)

const emit = defineEmits<{ close: [] }>()

const passwordRef = ref<HTMLElement | null>(null)
const copyState = ref<'idle' | 'copied' | 'manual'>('idle')
let resetTimer: ReturnType<typeof setTimeout> | null = null

function clearResetTimer(): void {
  if (resetTimer !== null) {
    clearTimeout(resetTimer)
    resetTimer = null
  }
}

function selectPasswordText(): void {
  const element = passwordRef.value
  if (!element || typeof window === 'undefined') return
  try {
    const selection = window.getSelection()
    if (!selection) return
    const range = document.createRange()
    range.selectNodeContents(element)
    selection.removeAllRanges()
    selection.addRange(range)
  } catch {
    // 选区不可用时仍保留上面的手动复制提示。
  }
}

async function copyPassword(): Promise<void> {
  try {
    if (typeof navigator === 'undefined' || !navigator.clipboard?.writeText) {
      throw new Error('clipboard unavailable')
    }
    await navigator.clipboard.writeText(props.initialPassword)
    copyState.value = 'copied'
    clearResetTimer()
    resetTimer = setTimeout(() => {
      copyState.value = 'idle'
    }, 2000)
  } catch {
    copyState.value = 'manual'
    selectPasswordText()
  }
}

onBeforeUnmount(clearResetTimer)
</script>

<template>
  <div class="initial-password" data-testid="initial-password-panel">
    <p v-if="accountHint" class="initial-password__account">
      请把下面这个初始密码交给 {{ accountHint }}
    </p>

    <div class="initial-password__box">
      <code ref="passwordRef" class="initial-password__value" data-testid="initial-password">
        {{ initialPassword }}
      </code>
    </div>

    <p class="initial-password__notice">
      这个密码只显示这一次，关掉就看不到了，请现在复制给对方，并要求其首次登录后立即修改。
    </p>

    <p
      v-if="copyState === 'manual'"
      class="initial-password__manual"
      role="status"
      data-testid="copy-manual-hint"
    >
      浏览器不允许自动复制，已为你选中密码，请手动复制。
    </p>

    <div class="initial-password__actions">
      <AppButton
        type="button"
        variant="secondary"
        data-testid="copy-password"
        @click="copyPassword"
      >
        {{ copyState === 'copied' ? '已复制' : '复制密码' }}
      </AppButton>
      <AppButton type="button" data-testid="close-initial-password" @click="emit('close')">
        我已记录，关闭
      </AppButton>
    </div>
  </div>
</template>

<style scoped>
.initial-password {
  display: grid;
  gap: var(--space-4);
}

.initial-password__account {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.9rem;
  line-height: 1.6;
}

.initial-password__box {
  padding: var(--space-4);
  background: var(--color-surface-muted);
  border: 1px dashed var(--color-border-strong);
  border-radius: var(--radius-sm);
  text-align: center;
}

.initial-password__value {
  display: inline-block;
  color: var(--color-text);
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 1.5rem;
  font-weight: 700;
  letter-spacing: 0.08em;
  word-break: break-all;
}

.initial-password__notice {
  margin: 0;
  color: var(--color-danger);
  font-size: 0.88rem;
  line-height: 1.6;
}

.initial-password__manual {
  margin: 0;
  padding: var(--space-2) var(--space-3);
  background: var(--color-primary-soft);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  color: var(--color-primary);
  font-size: 0.85rem;
  line-height: 1.5;
}

.initial-password__actions {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-3);
}
</style>
