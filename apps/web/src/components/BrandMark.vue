<script setup lang="ts">
withDefaults(
  defineProps<{
    size?: string
  }>(),
  { size: '1.35rem' },
)
</script>

<template>
  <svg
    class="brand-mark"
    viewBox="0 0 32 32"
    fill="none"
    aria-hidden="true"
    :style="{ width: size, height: size }"
  >
    <path
      d="M4 21.5C9 10.5 21 9.5 27 17.5"
      stroke="currentColor"
      stroke-width="2.4"
      stroke-linecap="round"
    />
    <circle cx="25" cy="9" r="3" fill="currentColor" />
    <path
      d="M4 26h24"
      stroke="currentColor"
      stroke-width="1.6"
      stroke-linecap="round"
      opacity="0.45"
    />
  </svg>
</template>

<style scoped>
.brand-mark {
  display: inline-block;
  flex: 0 0 auto;
  vertical-align: middle;
}
</style>
