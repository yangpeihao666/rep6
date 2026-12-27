<script setup lang="ts">
/**
 * 登录页：账密登录（POST /api/auth/login）+ 集团统一登录入口（OIDC 授权码+PKCE，client=mes）。
 * VITE_OIDC_ISSUER 未配置时统一登录按钮禁用并说明，不隐藏到让现场以为功能丢失。
 * 后端地址可改（存 localStorage），平板换网段/换服务器时现场可调。
 */
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { getApiBase, setApiBase } from '../api/client'
import { getOidcConfig, startOidcLogin, OIDC_ERROR_KEY } from '../api/oidc'
import { homePathFor, login, roles } from '../stores/auth'

const router = useRouter()
const username = ref('')
const password = ref('')
const apiBase = ref(getApiBase())
const busy = ref(false)
const error = ref(sessionStorage.getItem(OIDC_ERROR_KEY) || '')
sessionStorage.removeItem(OIDC_ERROR_KEY)

const oidcConfig = getOidcConfig()

async function submit() {
  error.value = ''
  setApiBase(apiBase.value)
  busy.value = true
  try {
    const user = await login(username.value.trim(), password.value)
    router.replace(homePathFor(user.roles ?? roles.value))
  } catch (e) {
    error.value = e instanceof Error ? e.message : '登录失败'
  } finally {
    busy.value = false
  }
}

async function sso() {
  if (!oidcConfig) return
  setApiBase(apiBase.value)
  try {
    await startOidcLogin(oidcConfig)
  } catch (e) {
    error.value = e instanceof Error ? e.message : '统一登录启动失败'
  }
}
</script>

<template>
  <div class="login-wrap">
    <div class="login-card">
      <h1>中央厨房 MES</h1>
      <p class="login-sub">生产计划 · 车间执行 · 质量追溯</p>
      <form @submit.prevent="submit">
        <label class="field"><span>账号</span>
          <input v-model="username" autocomplete="username" placeholder="请输入账号" />
        </label>
        <label class="field"><span>密码</span>
          <input v-model="password" type="password" autocomplete="current-password" placeholder="请输入密码" />
        </label>
        <p v-if="error" class="form-error">{{ error }}</p>
        <button class="btn btn-primary btn-xl btn-block" type="submit" :disabled="busy || !username || !password">
          {{ busy ? '登录中…' : '登录' }}
        </button>
      </form>

      <div class="login-divider">集团统一登录</div>
      <button class="btn btn-lg btn-block" :disabled="!oidcConfig" @click="sso">
        {{ oidcConfig ? '使用集团账号登录（SSO）' : '统一登录未配置' }}
      </button>
      <p v-if="!oidcConfig" class="muted small" style="text-align: center">
        未配置 VITE_OIDC_ISSUER，暂用账密登录；配置后此处启用 Keycloak 单点登录（client：mes）
      </p>

      <div class="api-base-row">
        <label class="field"><span>后端地址</span>
          <input v-model="apiBase" placeholder="http://localhost:8084" />
        </label>
        <p class="muted small">默认 http://localhost:8084，修改后点登录生效并保存在本机</p>
      </div>
    </div>
  </div>
</template>
