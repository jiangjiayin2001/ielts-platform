<script setup lang="ts">
import { computed, useId } from 'vue'

const props = withDefaults(
  defineProps<{
    modelValue: string
    label: string
    type?: string
    placeholder?: string
    autocomplete?: string
    name?: string
    hint?: string
    error?: string
    required?: boolean
  }>(),
  {
    type: 'text',
    placeholder: '',
    autocomplete: undefined,
    name: undefined,
    hint: '',
    error: '',
    required: false,
  },
)

const emit = defineEmits<{ 'update:modelValue': [value: string] }>()

const fieldId = useId()
const errorId = `${fieldId}-error`
const hintId = `${fieldId}-hint`

const describedBy = computed(() => {
  const ids: string[] = []
  if (props.error) ids.push(errorId)
  if (props.hint) ids.push(hintId)
  return ids.length > 0 ? ids.join(' ') : undefined
})

function onInput(event: Event) {
  emit('update:modelValue', (event.target as HTMLInputElement).value)
}
</script>

<template>
  <div class="app-field" :class="{ 'app-field--invalid': Boolean(error) }">
    <label class="app-field__label" :for="fieldId">
      {{ label }}
      <span v-if="required" aria-hidden="true">*</span>
    </label>

    <input
      :id="fieldId"
      class="app-field__input"
      :type="type"
      :name="name"
      :value="modelValue"
      :placeholder="placeholder"
      :autocomplete="autocomplete"
      :required="required"
      :aria-invalid="Boolean(error)"
      :aria-describedby="describedBy"
      @input="onInput"
    />

    <p v-if="error" :id="errorId" class="app-field__error" role="alert">{{ error }}</p>
    <p v-else-if="hint" :id="hintId" class="app-field__hint">{{ hint }}</p>
  </div>
</template>
