<template>
  <el-container style="height: 100vh">
    <el-aside
      :width="collapsed ? '64px' : '228px'"
      style="background: var(--vb-sidebar-bg); transition: width 0.2s; overflow-x: hidden"
    >
      <div class="brand">
        <span class="brand-logo">VB</span>
        <span v-if="!collapsed" class="brand-title">VibeBoot</span>
      </div>
      <el-menu
        :default-active="route.path"
        :collapse="collapsed"
        background-color="#1e293b"
        text-color="#cbd5e1"
        active-text-color="#38bdf8"
        router
        style="border-right: none"
      >
        <template v-for="item in authStore.menus" :key="item.code">
          <el-sub-menu v-if="item.type === 'DIR' && item.children?.length" :index="item.routePath || item.code">
            <template #title>
              <el-icon v-if="item.icon"><component :is="item.icon" /></el-icon>
              <span>{{ item.title }}</span>
            </template>
            <el-menu-item
              v-for="child in item.children"
              :key="child.code"
              :index="child.routePath || '/'"
            >
              <el-icon v-if="child.icon"><component :is="child.icon" /></el-icon>
              <template #title>{{ child.title }}</template>
            </el-menu-item>
          </el-sub-menu>

          <el-menu-item v-else :index="item.routePath || '/'">
            <el-icon v-if="item.icon"><component :is="item.icon" /></el-icon>
            <template #title>{{ item.title }}</template>
          </el-menu-item>
        </template>

        <el-menu-item index="/guide">
          <el-icon><Reading /></el-icon>
          <template #title>平台说明</template>
        </el-menu-item>
      </el-menu>
    </el-aside>

    <el-container>
      <el-header class="top-header">
        <div class="header-left">
          <el-button text @click="collapsed = !collapsed">
            <el-icon :size="18"><Fold v-if="!collapsed" /><Expand v-else /></el-icon>
          </el-button>
          <span class="page-title">{{ (route.meta.title as string) || '工作台' }}</span>
        </div>

        <div class="header-right">
          <el-button text icon="Reading" @click="router.push('/guide')">平台说明</el-button>
          <el-tag size="small" type="info" effect="plain">
            数据范围: {{ dataScopeLabel }}
          </el-tag>
          <el-dropdown @command="handleCommand">
            <span class="user-dropdown">
              <el-avatar :size="28" style="background: #2563eb; margin-right: 8px">
                {{ authStore.profile?.nickname?.slice(0, 1) || 'U' }}
              </el-avatar>
              <span>{{ authStore.profile?.nickname || authStore.profile?.username }}</span>
              <el-icon class="el-icon--right"><ArrowDown /></el-icon>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item disabled>
                  角色: {{ authStore.profile?.roles.join(', ') }}
                </el-dropdown-item>
                <el-dropdown-item divided command="logout">退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>

      <el-main style="padding: 20px; overflow-y: auto">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup lang="ts">
/**
 * 系统主布局容器组件：包含可折叠动态菜单侧边栏、顶部用户信息栏与子页面路由出口。
 */
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { resetDynamicRoutes } from '../router'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const collapsed = ref(false)

/** 数据权限范围编码到中文说明的映射 */
const scopeMap: Record<string, string> = {
  ALL: '全部数据',
  DEPT_AND_CHILD: '本部门及下级',
  DEPT: '仅本部门',
  SELF: '仅本人'
}

/** 当前用户数据范围展示标签 */
const dataScopeLabel = computed(() => {
  const s = authStore.profile?.dataScope || 'SELF'
  return scopeMap[s] || s
})

/** 处理右上角用户菜单操作（如退出登录） */
async function handleCommand(cmd: string) {
  if (cmd === 'logout') {
    await authStore.logout()
    resetDynamicRoutes()
    router.replace('/login')
  }
}
</script>

<style scoped>
.brand {
  height: 56px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  color: #f8fafc;
  font-weight: 700;
  font-size: 18px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
}

.brand-logo {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  border-radius: 6px;
  background: linear-gradient(135deg, #38bdf8, #2563eb);
  font-size: 14px;
}

.top-header {
  height: 56px;
  background: #ffffff;
  border-bottom: 1px solid #e2e8f0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 20px;
}

.header-left {
  display: flex;
  align-items: center;
  gap: 8px;
}

.page-title {
  font-size: 15px;
  font-weight: 600;
  color: #0f172a;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 16px;
}

.user-dropdown {
  display: inline-flex;
  align-items: center;
  cursor: pointer;
  color: #334155;
  font-size: 14px;
}
</style>
