/**
 * 路由：hash 模式（平板静态托管免服务端 rewrite，PWA 离线壳也靠它）。
 * 列表条件进 URL query、详情独立页；meta.menu 对应角色权限表，守卫统一拦截。
 */
import { createRouter, createWebHashHistory, type RouteRecordRaw } from 'vue-router'
import { canAccessMenu, homePathFor, isLoggedIn, roles } from '../stores/auth'

const routes: RouteRecordRaw[] = [
  { path: '/login', component: () => import('../views/LoginView.vue'), meta: { public: true } },
  { path: '/', redirect: () => homePathFor(roles.value) },
  { path: '/dashboard', component: () => import('../views/DashboardView.vue'), meta: { menu: 'dashboard' } },
  { path: '/plans', component: () => import('../views/PlansView.vue'), meta: { menu: 'plans' } },
  { path: '/plans/:id', component: () => import('../views/PlanDetailView.vue'), meta: { menu: 'plans' } },
  { path: '/work-orders', component: () => import('../views/WorkOrdersView.vue'), meta: { menu: 'workOrders' } },
  { path: '/work-orders/:id/execute', component: () => import('../views/WorkOrderExecuteView.vue'), meta: { menu: 'workOrders' } },
  { path: '/quality', component: () => import('../views/QualityView.vue'), meta: { menu: 'quality' } },
  { path: '/trace', component: () => import('../views/TraceView.vue'), meta: { menu: 'trace' } },
  { path: '/master', component: () => import('../views/MasterView.vue'), meta: { menu: 'master' } },
  { path: '/reports', component: () => import('../views/ReportsView.vue'), meta: { menu: 'reports' } },
  { path: '/integration', component: () => import('../views/IntegrationView.vue'), meta: { menu: 'integration' } },
  { path: '/:pathMatch(.*)*', redirect: '/' },
]

export const router = createRouter({
  history: createWebHashHistory(),
  routes,
})

router.beforeEach((to) => {
  if (to.meta.public) {
    // 已登录再进登录页直接回落地页（操作员回车间工单）
    return isLoggedIn.value ? homePathFor(roles.value) : true
  }
  if (!isLoggedIn.value) return '/login'
  const menu = to.meta.menu as string | undefined
  if (menu && !canAccessMenu(menu)) return homePathFor(roles.value)
  return true
})
