<script setup lang="ts">
import { computed } from 'vue'

import type { AccountStatus } from '../../../api/types'
import { ACCOUNT_STATUS_LABELS } from '../../../constants/accounts'
import { formatDateTime } from '../../../utils/format'

const props = withDefaults(
  defineProps<{
    status: AccountStatus
    lockedUntil?: string | null
  }>(),
  { lockedUntil: null },
)

const label = computed(() => ACCOUNT_STATUS_LABELS[props.status])

const lockedTitle = computed<string | undefined>(() => {
  if (props.status !== 'LOCKED' || !props.lockedUntil) return undefined
  const formatted = formatDateTime(props.lockedUntil)
  const time = /(\d{2}:\d{2})$/.exec(formatted)?.[1]
  return `锁定至 ${time ?? formatted}`
})
</script>

<template>
  <span
    class="account-status"
    :class="`account-status--${status.toLowerCase()}`"
    :title="lockedTitle"
  >
    {{ label }}
  </span>
</template>

<style scoped>
.account-status {
  display: inline-block;
  padding: 0.18rem 0.6rem;
  border: 1px solid transparent;
  border-radius: 999px;
  font-size: 0.8rem;
  font-weight: 700;
  white-space: nowrap;
}

.account-status--active {
  background: var(--color-success-soft);
  border-color: var(--color-success-border);
  color: var(--color-success);
}

.account-status--pending {
  background: var(--color-surface-muted);
  border-color: var(--color-border);
  color: var(--color-text-subtle);
}

.account-status--disabled {
  background: var(--color-highlight);
  border-color: var(--color-border-strong);
  color: var(--color-text);
}

.account-status--locked {
  background: var(--color-danger-soft);
  border-color: var(--color-danger-border);
  color: var(--color-danger);
}
</style>
