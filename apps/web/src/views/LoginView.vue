<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import { ApiClientError } from '../api/http'
import AppButton from '../components/AppButton.vue'
import AppField from '../components/AppField.vue'
import { ERROR_CODES, formatErrorMessage, mapFieldErrors } from '../constants/errorCodes'
import { homePathForRole } from '../constants/roles'
import { ROUTES, safeRedirectPath } from '../constants/routes'
import { useAuthStore } from '../stores/auth'
import { isAsciiPrintable, validateEmail } from '../utils/validation'
const router = useRouter()
const route = useRoute()
const auth = useAuthStore()

const form = reactive({ email: '', password: '' })
const fieldErrors = reactive<Record<string, string>>({})
const formError = ref('')
const passwordVisible = ref(false)
const passwordFieldType = computed(() => (passwordVisible.value ? 'text' : 'password'))
const isSubmitting = computed(() => auth.isLoading)
const loginNotice = computed(() => {
  const raw = route.query.notice
  return typeof raw === 'string' ? raw : ''
})

async function onSubmit() {
  if (isSubmitting.value) return
  formError.value = ''
  for (const key of Object.keys(fieldErrors)) delete fieldErrors[key]

  const emailError = validateEmail(form.email)
  if (emailError) fieldErrors.email = emailError
  if (!form.password) fieldErrors.password = '请输入密码'
  else if (!isAsciiPrintable(form.password))
    fieldErrors.password = '密码里有中文、空格或全角字符，请切换英文输入法后重新输入'
  if (emailError || fieldErrors.password) return

  try {
    await auth.login({ email: form.email.trim(), password: form.password })
    const redirect = safeRedirectPath(route.query.redirect)
    await router.replace(redirect ?? homePathForRole(auth.role))
  } catch (error) {
    if (error instanceof ApiClientError) {
      formError.value = error.message
      Object.assign(fieldErrors, mapFieldErrors(error.details))
    } else {
      formError.value = formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
    }
  }
}
</script>

<template>
  <main class="page-shell">
    <section class="auth-card" aria-labelledby="login-title">
      <p class="auth-eyebrow">岸上雅思 · Ashore</p>
      <RouterLink class="auth-back-home" :to="ROUTES.ROOT">← 回到首页</RouterLink>
      <h1 id="login-title" class="auth-title">欢迎回来</h1>
      <p class="auth-subtitle">使用邮箱和密码登录，继续你的雅思学习之旅。</p>

      <p v-if="loginNotice" class="login-notice" role="status" data-testid="login-notice">
        {{ loginNotice }}
      </p>

      <form class="auth-form" novalidate @submit.prevent="onSubmit">
        <p v-if="formError" class="form-alert" role="alert" data-testid="form-error">
          {{ formError }}
        </p>

        <AppField
          v-model="form.email"
          label="邮箱"
          type="email"
          name="email"
          autocomplete="email"
          placeholder="请输入邮箱"
          required
          :error="fieldErrors.email"
        />

        <AppField
          v-model="form.password"
          label="密码"
          :type="passwordFieldType"
          name="password"
          autocomplete="current-password"
          placeholder="请输入密码"
          required
          :error="fieldErrors.password"
        />

        <button
          type="button"
          class="password-toggle"
          data-testid="password-toggle"
          @click="passwordVisible = !passwordVisible"
        >
          {{ passwordVisible ? '隐藏密码' : '显示密码' }}
        </button>

        <AppButton type="submit" :loading="isSubmitting">
          {{ isSubmitting ? '登录中…' : '登录' }}
        </AppButton>
      </form>

      <p class="auth-footer">还没有账号？<RouterLink :to="ROUTES.REGISTER">立即注册</RouterLink></p>
    </section>
  </main>
</template>

<style scoped>
.password-toggle {
  align-self: flex-end;
  margin: -0.35rem 0 0;
  padding: 0;
  background: none;
  border: none;
  color: var(--color-primary);
  font-size: 0.85rem;
  cursor: pointer;
}

.login-notice {
  margin: 0 0 1rem;
  padding: 0.75rem 0.9rem;
  background: var(--color-success-soft);
  border: 1px solid var(--color-success-border);
  border-radius: var(--radius-sm);
  color: var(--color-success);
  font-size: 0.9rem;
  line-height: 1.5;
}
</style>
