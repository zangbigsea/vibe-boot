/**
 * 前端路由配置与动态业务视图加载器：
 * 根据后端返回的菜单树自动解析 core/views 与 modules/** 下的 Vue 组件，新增业务页面无需改动本文件。
 */
import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import type { MenuNode } from '../api/auth'
import { getToken } from '../api/http'
import { useAuthStore } from '../stores/auth'

// 预扫描核心视图、BI 渲染视图与业务扩展区视图，供动态路由按组件路径按需匹配
const viewModules = import.meta.glob([
  '../views/**/*.vue',
  '../bi/**/*.vue',
  '../../modules/**/*.vue'
])

/** 根据后端声明的组件路径查找对应的异步 Vue 组件加载器 */
function resolveViewComponent(componentPath?: string) {
  if (!componentPath) return undefined
  const normalized = componentPath.replace(/^\/+/, '').replace(/\.vue$/, '')
  const candidates = [
    `../${normalized.replace(/^core\//, '')}.vue`,
    `../../${normalized}.vue`
  ]
  for (const key of candidates) {
    if (viewModules[key]) {
      return viewModules[key]
    }
  }
  return undefined
}

const staticRoutes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('../views/LoginView.vue'),
    meta: { title: '登录' }
  },
  {
    path: '/',
    name: 'MainLayout',
    component: () => import('../layout/MainLayout.vue'),
    children: [
      {
        path: '',
        name: 'Home',
        component: () => import('../views/HomeView.vue'),
        meta: { title: '工作台' }
      },
      {
        path: 'guide',
        name: 'PlatformGuide',
        component: () => import('../views/GuideView.vue'),
        meta: { title: '平台说明' }
      },
      {
        path: 'bi/view/:code',
        name: 'BiDashboardDynamic',
        component: () => import('../bi/BiDashboardPage.vue'),
        meta: { title: '数据分析看板' }
      },
      {
        path: 'bi/report/:code',
        name: 'BiReportDynamic',
        component: () => import('../bi/BiReportPage.vue'),
        meta: { title: '数据分析报表' }
      }
    ]
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes: staticRoutes
})

let dynamicRoutesRegistered = false

/** 递归将后端菜单树注册为 MainLayout 下的动态子路由 */
function registerMenuRoutes(nodes: MenuNode[], overwrite = false) {
  for (const node of nodes) {
    if (node.type === 'MENU' && node.routePath && node.routePath !== '/' && node.component) {
      const comp = resolveViewComponent(node.component)
      if (comp) {
        if (overwrite && router.hasRoute(node.code)) {
          router.removeRoute(node.code)
        }
        if (!router.hasRoute(node.code)) {
          router.addRoute('MainLayout', {
            path: node.routePath,
            name: node.code,
            component: comp,
            meta: {
              title: node.title,
              dashboardCode: node.code.startsWith('bi_dash_') ? node.code.slice('bi_dash_'.length) : undefined,
              reportCode: node.code.startsWith('bi_rpt_') ? node.code.slice('bi_rpt_'.length) : undefined
            }
          })
        }
      }
    }
    if (node.children?.length) {
      registerMenuRoutes(node.children, overwrite)
    }
  }
}

const FALLBACK_ROUTE_NAME = 'FallbackRedirect'

/** 确保根级兜底路由始终注册在路由表末尾，避免未知或失效路径导致白屏 */
function ensureFallbackRoute() {
  if (router.hasRoute(FALLBACK_ROUTE_NAME)) {
    router.removeRoute(FALLBACK_ROUTE_NAME)
  }
  router.addRoute({
    path: '/:pathMatch(.*)*',
    name: FALLBACK_ROUTE_NAME,
    redirect: '/'
  })
}

router.beforeEach(async (to) => {
  const token = getToken()
  if (!token) {
    dynamicRoutesRegistered = false
    if (to.path !== '/login') {
      return { path: '/login', query: { redirect: to.fullPath } }
    }
    return true
  }

  if (to.path === '/login') {
    return { path: '/' }
  }

  const authStore = useAuthStore()
  if (!authStore.loaded) {
    try {
      await authStore.fetchMe()
    } catch {
      authStore.clear()
      return { path: '/login' }
    }
  }

  if (!dynamicRoutesRegistered) {
    registerMenuRoutes(authStore.menus)
    ensureFallbackRoute()
    dynamicRoutesRegistered = true
    return to.fullPath
  }

  return true
})

/** 菜单管理变更后同步更新动态路由表 */
export function syncMenuRoutes(nodes: MenuNode[]) {
  registerMenuRoutes(nodes, true)
  ensureFallbackRoute()
  dynamicRoutesRegistered = true
}

/** 重置动态路由注册状态（登出或切换账号时调用） */
export function resetDynamicRoutes() {
  dynamicRoutesRegistered = false
}

export default router
