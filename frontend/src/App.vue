<script setup lang="ts">
/**
 * 应用外壳：双形态菜单——车间端（工单执行/质检/追溯，平板高频）与
 * 管理端（工作台/计划/主数据/报表/集成）。按角色显隐，登录页无外壳。
 */
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { authState, canAccessMenu, clearSession, roles } from './stores/auth'

const route = useRoute()
const router = useRouter()
const showShell = computed(() => route.path !== '/login')

const workshopNav = [
  { menu: 'workOrders', path: '/work-orders', label: '车间工单' },
  { menu: 'quality', path: '/quality', label: '质检判定' },
  { menu: 'trace', path: '/trace', label: '批次追溯' },
]
const manageNav = [
  { menu: 'dashboard', path: '/dashboard', label: '工作台' },
  { menu: 'plans', path: '/plans', label: '生产计划' },
  { menu: 'master', path: '/master', label: '主数据' },
  { menu: 'reports', path: '/reports', label: '生产报表' },
  { menu: 'integration', path: '/integration', label: '集成异常' },
]
const visibleWorkshop = computed(() => workshopNav.filter((n) => canAccessMenu(n.menu, roles.value)))
const visibleManage = computed(() => manageNav.filter((n) => canAccessMenu(n.menu, roles.value)))

function logout() {
  clearSession()
  router.replace('/login')
}
</script>

<template>
  <RouterView v-if="!showShell" />
  <div v-else class="shell">
    <aside class="sidebar">
      <div class="brand">中央厨房 MES<small>车间平板 · 生产执行</small></div>
      <template v-if="visibleWorkshop.length">
        <div class="nav-group">车间端</div>
        <RouterLink v-for="n in visibleWorkshop" :key="n.path" class="nav-item" :to="n.path">{{ n.label }}</RouterLink>
      </template>
      <template v-if="visibleManage.length">
        <div class="nav-group">管理端</div>
        <RouterLink v-for="n in visibleManage" :key="n.path" class="nav-item" :to="n.path">{{ n.label }}</RouterLink>
      </template>
      <div class="sidebar-foot">
        <div>{{ authState.user?.displayName || authState.user?.username || '' }}</div>
        <div class="small">{{ roles.join(' / ') }}</div>
        <button class="btn" style="margin-top: 10px; width: 100%" @click="logout">退出登录</button>
      </div>
    </aside>
    <main class="main">
      <RouterView />
    </main>
  </div>
</template>
