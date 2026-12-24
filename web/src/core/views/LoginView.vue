<template>
  <div class="login-page">
    <div class="login-ambient login-ambient--tl" />
    <div class="login-ambient login-ambient--br" />

    <div class="login-card">
      <div class="login-header">
        <div class="login-brand">
          <span class="login-emblem">VB</span>
          <div>
            <h1 class="login-title">{{ siteStore.title }}</h1>
            <p class="login-subtitle">{{ siteStore.subtitle }}</p>
          </div>
        </div>
        <el-tag :type="captchaEnabled ? 'primary' : 'info'" effect="light" size="small" round>
          {{ captchaEnabled ? '图像安全验证' : '免验证码模式' }}
        </el-tag>
      </div>

      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        size="large"
        label-position="top"
        require-asterisk-position="right"
        class="login-form"
        @submit.prevent="handleSubmit"
      >
        <el-form-item label="用户名" prop="username">
          <el-input
            v-model="form.username"
            placeholder="请输入用户名"
            prefix-icon="User"
            clearable
          />
        </el-form-item>

        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            placeholder="请输入密码"
            prefix-icon="Lock"
            show-password
          />
        </el-form-item>

        <el-form-item style="margin-top: 22px; margin-bottom: 12px">
          <el-button
            type="primary"
            native-type="submit"
            :loading="loading"
            class="login-submit"
          >
            登录
          </el-button>
        </el-form-item>
      </el-form>

      <div class="demo-bar">
        <span class="demo-label">演示账号：</span>
        <div class="demo-links">
          <el-button link type="primary" size="small" @click="quickLogin('admin', 'admin123')">
            管理员
          </el-button>
          <span class="demo-sep">·</span>
          <el-button link type="primary" size="small" @click="quickLogin('manager', 'manager123')">
            经理
          </el-button>
          <span class="demo-sep">·</span>
          <el-button link type="primary" size="small" @click="quickLogin('demo', 'demo123')">
            业务员
          </el-button>
        </div>
      </div>
    </div>

    <!-- Tianai 行为图像验证码弹窗 -->
    <BehaviorCaptchaModal
      v-model="captchaModalVisible"
      @verified="onCaptchaVerified"
      @cancel="loading = false"
    />
  </div>
</template>

<script setup lang="ts">
/**
 * 系统登录页：
 * 采用简洁居中的企业级单卡片登录表单，启动时同步后端验证码开关，
 * 开启时弹出 Tianai 行为图像验证码校验通过后再提交登录，关闭时支持直接登录。
 */
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import type { FormInstance, FormRules } from 'element-plus'
import { authApi } from '../api/auth'
import BehaviorCaptchaModal from '../components/BehaviorCaptchaModal.vue'
import { resetDynamicRoutes } from '../router'
import { useAuthStore } from '../stores/auth'
import { useSiteStore } from '../stores/site'

const router = useRouter()
const route = useRoute()
const authStore = useAuthStore()
const siteStore = useSiteStore()

const formRef = ref<FormInstance>()
const loading = ref(false)
const captchaEnabled = ref(true)
const captchaConfigLoaded = ref(false)
const captchaModalVisible = ref(false)

const form = reactive({
  username: '',
  password: ''
})

const rules: FormRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

/** 同步后端行为图像验证码开关状态，拉取失败时保留安全默认开启状态 */
async function loadCaptchaConfig() {
  try {
    const cfg = await authApi.getCaptchaConfig(true)
    captchaEnabled.value = Boolean(cfg.enabled)
    captchaConfigLoaded.value = true
    return true
  } catch {
    captchaConfigLoaded.value = false
    return false
  }
}

/** 填充演示账号信息并进入登录流程 */
function quickLogin(username: string, password: string) {
  form.username = username
  form.password = password
  handleSubmit()
}

/** 校验表单并根据后端开关决定弹出行为验证码或直接登录 */
async function handleSubmit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return

  if (!captchaConfigLoaded.value) {
    await loadCaptchaConfig()
  }

  if (captchaEnabled.value) {
    captchaModalVisible.value = true
    return
  }
  await executeLogin()
}

/** 图像验证通过回调：携带一次性授权凭证完成登录 */
async function onCaptchaVerified(captchaToken: string) {
  await executeLogin(captchaToken)
}

/** 调用认证接口完成登录并跳转目标路由 */
async function executeLogin(captchaToken?: string) {
  loading.value = true
  try {
    await authStore.login(form.username.trim(), form.password, captchaToken)
    resetDynamicRoutes()
    const redirect = (route.query.redirect as string) || '/'
    router.replace(redirect)
  } catch (err: unknown) {
    const resp = (err as { response?: { status?: number; data?: { message?: string } } })?.response
    const msg = resp?.data?.message || ''
    if (resp?.status === 400 && (msg.includes('图像安全验证') || msg.includes('图像验证'))) {
      captchaEnabled.value = true
      captchaConfigLoaded.value = true
      captchaModalVisible.value = true
    }
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  await Promise.all([siteStore.load(), loadCaptchaConfig()])
})
</script>

<style scoped>
.login-page {
  position: relative;
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  overflow: hidden;
  background: linear-gradient(145deg, #f8fafc 0%, #eff6ff 52%, #f0fdfa 100%);
}

.login-ambient {
  position: absolute;
  border-radius: 50%;
  filter: blur(80px);
  opacity: 0.35;
  pointer-events: none;
}

.login-ambient--tl {
  width: 360px;
  height: 360px;
  top: -120px;
  left: -100px;
  background: #1e9fff;
}

.login-ambient--br {
  width: 340px;
  height: 340px;
  right: -100px;
  bottom: -120px;
  background: #16baaa;
}

.login-card {
  position: relative;
  z-index: 1;
  width: 100%;
  max-width: 410px;
  padding: 36px 34px 28px;
  background: #ffffff;
  border: 1px solid #e2e8f0;
  border-radius: 14px;
  box-shadow: 0 18px 45px rgba(15, 23, 42, 0.08);
}

.login-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 26px;
}

.login-brand {
  display: flex;
  align-items: center;
  gap: 12px;
}

.login-emblem {
  width: 42px;
  height: 42px;
  border-radius: 11px;
  background: linear-gradient(135deg, #1e9fff, #2563eb);
  color: #ffffff;
  font-size: 16px;
  font-weight: 800;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 8px 18px rgba(30, 159, 255, 0.25);
}

.login-title {
  margin: 0;
  font-size: 20px;
  font-weight: 700;
  color: #0f172a;
  line-height: 1.25;
}

.login-subtitle {
  margin: 2px 0 0;
  font-size: 13px;
  color: #64748b;
}

.login-form :deep(.el-form-item__label) {
  font-weight: 500;
  color: #334155;
}

.login-submit {
  width: 100%;
  height: 42px;
  font-size: 15px;
  font-weight: 600;
  border-radius: 8px;
}

.demo-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-top: 16px;
  margin-top: 8px;
  border-top: 1px dashed #e2e8f0;
  font-size: 12.5px;
  color: #64748b;
}

.demo-label {
  white-space: nowrap;
}

.demo-links {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.demo-sep {
  color: #cbd5e1;
}
</style>
