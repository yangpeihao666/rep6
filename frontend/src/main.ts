/**
 * 入口：先处理 OIDC 回调（?code=&state= 换 token + /me），再挂载应用；
 * 生产环境注册 Service Worker（PWA 可安装、静态壳离线缓存，API 永不缓存）。
 */
import { createApp } from 'vue'
import App from './App.vue'
import { router } from './router'
import { setUnauthorizedHandler } from './api/client'
import { handleOidcCallbackIfPresent, OIDC_ERROR_KEY } from './api/oidc'
import { clearSession, homePathFor, loginWithToken, refreshMe, roles } from './stores/auth'
import './styles.css'

setUnauthorizedHandler(() => {
  clearSession()
  if (router.currentRoute.value.path !== '/login') router.replace('/login')
})

async function bootstrap() {
  try {
    const oidcToken = await handleOidcCallbackIfPresent()
    if (oidcToken) {
      const user = await loginWithToken(oidcToken)
      await router.replace(homePathFor(user.roles ?? roles.value))
    } else {
      // 已有登录态时后台刷新角色，不阻塞首屏（车间 Wi-Fi 抖动也能先打开）
      void refreshMe()
    }
  } catch (e) {
    sessionStorage.setItem(OIDC_ERROR_KEY, e instanceof Error ? e.message : '统一登录失败，请用账密登录')
    await router.replace('/login')
  }
  createApp(App).use(router).mount('#app')

  if (import.meta.env.PROD && 'serviceWorker' in navigator) {
    // SW 路径随 base（子路径部署时 VITE_BASE=/mes/）
    navigator.serviceWorker.register(`${import.meta.env.BASE_URL}sw.js`).catch(() => {
      // 注册失败不影响使用，仅失去离线壳/安装能力
    })
  }
}

void bootstrap()
