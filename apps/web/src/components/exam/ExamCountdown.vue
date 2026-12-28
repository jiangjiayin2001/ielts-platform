<script setup lang="ts">
import { computed } from 'vue'

import { formatExamCountdown } from '../../constants/papers'

const props = withDefaults(
  defineProps<{
    remainingSeconds: number
    warningThreshold?: number
  }>(),
  { warningThreshold: 300 },
)

const display = computed(() => formatExamCountdown(props.remainingSeconds))
const isWarning = computed(() => props.remainingSeconds <= props.warningThreshold)
</script>

<template>
  <span
    class="exam-countdown"
    :class="{ 'exam-countdown--warning': isWarning }"
    role="timer"
    aria-live="polite"
    data-testid="exam-countdown"
  >
    {{ display }}
  </span>
</template>

<style scoped>
.exam-countdown {
  display: inline-flex;
  align-items: center;
  min-width: 4.5rem;
  justify-content: center;
  padding: 0.2rem 0.55rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  color: var(--color-text);
  font-size: 0.95rem;
  font-variant-numeric: tabular-nums;
  font-weight: 700;
  letter-spacing: 0.04em;
}

.exam-countdown--warning {
  background: var(--color-danger-soft);
  border-color: var(--color-danger-border);
  color: var(--color-danger);
  animation: exam-countdown-pulse 1.4s ease-in-out infinite;
}

@keyframes exam-countdown-pulse {
  0%,
  100% {
    opacity: 1;
  }

  50% {
    opacity: 0.65;
  }
}

@media (prefers-reduced-motion: reduce) {
  .exam-countdown--warning {
    animation: none;
  }
}
</style>
