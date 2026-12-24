<template>
  <el-container style="height: 100vh">
    <el-aside
      :width="collapsed ? '64px' : '228px'"
      style="background: var(--vb-sidebar-bg); transition: width 0.2s; overflow-x: hidden"
    >
      <div class="brand">
        <span class="brand-logo">{{ brandInitials }}</span>
        <span v-if="!collapsed" class="brand-title">{{ siteStore.title }}</span>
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
                <el-dropdown-item divided command="profile">个人中心</el-dropdown-item>
                <el-dropdown-item command="password">修改密码</el-dropdown-item>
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

    <!-- 个人中心弹窗 -->
    <el-dialog v-model="profileVisible" title="个人中心" width="520px" :close-on-press-escape="true">
      <el-form
        ref="profileFormRef"
        :model="profileForm"
        :rules="profileRules"
        label-width="84px"
        label-position="left"
        require-asterisk-position="right"
      >
        <el-form-item label="登录账号">
          <el-input :model-value="authStore.profile?.username || '-'" readonly />
        </el-form-item>
        <el-form-item label="所属角色">
          <el-input :model-value="authStore.profile?.roles.join(' / ') || '-'" readonly />
        </el-form-item>
        <el-form-item label="数据范围">
          <el-input :model-value="dataScopeLabel" readonly />
        </el-form-item>
        <el-form-item label="用户昵称" prop="nickname">
          <el-input v-model="profileForm.nickname" placeholder="请输入用户昵称" maxlength="64" />
        </el-form-item>
        <el-form-item label="电子邮箱" prop="email">
          <el-input v-model="profileForm.email" placeholder="请输入电子邮箱" maxlength="120" />
        </el-form-item>
        <el-form-item label="手机号码" prop="phone">
          <el-input v-model="profileForm.phone" placeholder="请输入手机号码" maxlength="32" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="profileVisible = false">关闭</el-button>
        <el-button type="primary" :loading="savingProfile" @click="saveProfile">保存资料</el-button>
      </template>
    </el-dialog>

    <!-- 修改密码弹窗 -->
    <el-dialog v-model="pwdVisible" title="修改密码" width="480px" :close-on-press-escape="true">
      <el-form
        ref="pwdFormRef"
        :model="pwdForm"
        :rules="pwdRules"
        label-width="88px"
        label-position="left"
        require-asterisk-position="right"
      >
        <el-form-item label="原密码" prop="oldPassword">
          <el-input v-model="pwdForm.oldPassword" type="password" show-password placeholder="请输入当前登录密码" />
        </el-form-item>
        <el-form-item label="新密码" prop="newPassword">
          <el-input v-model="pwdForm.newPassword" type="password" show-password placeholder="请输入新密码（6-64位）" />
        </el-form-item>
        <el-form-item label="确认密码" prop="confirmPassword">
          <el-input v-model="pwdForm.confirmPassword" type="password" show-password placeholder="请再次输入新密码" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="pwdVisible = false">关闭</el-button>
        <el-button type="primary" :loading="savingPwd" @click="savePassword">确认修改</el-button>
      </template>
    </el-dialog>
  </el-container>
</template>

<script setup lang="ts">
/**
 * 系统主布局容器组件：包含可折叠动态菜单侧边栏、顶部用户信息栏与子页面路由出口。
 */
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import type { FormInstance, FormRules } from 'element-plus'
import { authApi } from '../api/auth'
import { useAuthStore } from '../stores/auth'
import { useSiteStore } from '../stores/site'
import { resetDynamicRoutes } from '../router'
import { uiNotify } from '../utils/notify'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const siteStore = useSiteStore()
const brandInitials = computed(() => (siteStore.title || 'VB').slice(0, 2).toUpperCase())
const collapsed = ref(false)
const profileVisible = ref(false)
const savingProfile = ref(false)
const profileFormRef = ref<FormInstance>()
const profileForm = reactive({ nickname: '', email: '', phone: '' })
const profileRules: FormRules = {
  nickname: [{ required: true, whitespace: true, message: '请输入用户昵称', trigger: 'blur' }],
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }]
}

const pwdVisible = ref(false)
const savingPwd = ref(false)
const pwdFormRef = ref<FormInstance>()
const pwdForm = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })
const pwdRules: FormRules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 64, message: '新密码长度须为 6-64 位', trigger: 'blur' }
  ],
  confirmPassword: [
    {
      required: true,
      validator: (_rule, value: string, callback) => {
        if (!value) {
          callback(new Error('请再次输入新密码'))
          return
        }
        if (value !== pwdForm.newPassword) {
          callback(new Error('两次输入的新密码不一致'))
          return
        }
        callback()
      },
      trigger: 'blur'
    }
  ]
}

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

/** 处理右上角用户菜单操作（个人中心、修改密码、退出登录） */
async function handleCommand(cmd: string) {
  if (cmd === 'profile') {
    profileForm.nickname = authStore.profile?.nickname || ''
    profileForm.email = authStore.profile?.email || ''
    profileForm.phone = authStore.profile?.phone || ''
    profileVisible.value = true
    await nextTick()
    profileFormRef.value?.clearValidate()
    return
  }
  if (cmd === 'password') {
    Object.assign(pwdForm, { oldPassword: '', newPassword: '', confirmPassword: '' })
    pwdVisible.value = true
    await nextTick()
    pwdFormRef.value?.clearValidate()
    return
  }
  if (cmd === 'logout') {
    await authStore.logout()
    resetDynamicRoutes()
    router.replace('/login')
  }
}

/** 保存当前登录用户个人资料并刷新会话信息 */
async function saveProfile() {
  const valid = await profileFormRef.value?.validate().catch(() => false)
  if (!valid) return
  savingProfile.value = true
  try {
    const updated = await authApi.updateProfile({
      nickname: profileForm.nickname.trim(),
      email: profileForm.email.trim() || undefined,
      phone: profileForm.phone.trim() || undefined
    })
    authStore.profile = updated
    uiNotify.success('个人资料已更新')
    profileVisible.value = false
  } catch {
    return
  } finally {
    savingProfile.value = false
  }
}

/** 修改当前登录用户密码 */
async function savePassword() {
  const valid = await pwdFormRef.value?.validate().catch(() => false)
  if (!valid) return
  savingPwd.value = true
  try {
    await authApi.changePassword({
      oldPassword: pwdForm.oldPassword,
      newPassword: pwdForm.newPassword
    })
    uiNotify.success('密码修改成功，请妥善保管新密码')
    pwdVisible.value = false
  } catch {
    return
  } finally {
    savingPwd.value = false
  }
}

onMounted(() => {
  siteStore.load()
})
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
