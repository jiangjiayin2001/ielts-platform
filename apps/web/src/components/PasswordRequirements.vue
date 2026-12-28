<script setup lang="ts">
import { computed } from 'vue'

import { passwordRequirements } from '../utils/validation'

const props = defineProps<{ value: string }>()

const rules = computed(() => passwordRequirements(props.value))
</script>

<template>
  <ul class="password-rules" aria-label="密码要求" data-testid="password-rules">
    <li
      v-for="rule in rules"
      :key="rule.key"
      class="password-rules__item"
      :class="rule.ok ? 'password-rules__item--ok' : 'password-rules__item--missing'"
      :data-testid="`password-rule-${rule.key}`"
    >
      <span class="password-rules__mark" aria-hidden="true">{{ rule.ok ? '✓' : '○' }}</span>
      <span>{{ rule.label }}</span>
    </li>
  </ul>
</template>

<style scoped>
.password-rules {
  display: grid;
  gap: 0.3rem;
  margin: -0.2rem 0 0;
  padding: 0.65rem 0.8rem;
  list-style: none;
  background: var(--color-surface-muted, #f6f8fb);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
}

.password-rules__item {
  display: flex;
  gap: 0.4rem;
  align-items: baseline;
  color: var(--color-text-muted);
  font-size: 0.8rem;
  line-height: 1.45;
}

.password-rules__item--ok {
  color: var(--color-success);
}

.password-rules__item--missing {
  color: var(--color-text-muted);
}

.password-rules__mark {
  flex: none;
  width: 1rem;
  font-weight: 700;
  text-align: center;
}
</style>
