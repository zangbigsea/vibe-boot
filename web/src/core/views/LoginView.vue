<template>
  <div class="login-page">
    <el-card class="login-card" shadow="always">
      <div class="login-header">
        <div class="logo-badge">VB</div>
        <h1>VibeBoot</h1>
        <p>AI-Native Java 单体应用脚手架</p>
      </div>

      <el-form ref="formRef" :model="form" :rules="rules" size="large" @submit.prevent="handleSubmit">
        <el-form-item prop="username">
          <el-input v-model="form.username" placeholder="用户名" prefix-icon="User" />
        </el-form-item>
        <el-form-item prop="password">
          <el-input
            v-model="form.password"
            type="password"
            placeholder="密码"
            prefix-icon="Lock"
            show-password
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" native-type="submit" :loading="loading" style="width: 100%">
            登 录
          </el-button>
        </el-form-item>
      </el-form>

      <el-divider>一键体验演示账号</el-divider>
      <div class="demo-accounts">
        <el-button size="small" plain @click="quickLogin('admin', 'admin123')">
          超级管理员 (admin)
        </el-button>
        <el-button size="small" plain @click="quickLogin('manager', 'manager123')">
          部门经理 (manager)
        </el-button>
        <el-button size="small" plain @click="quickLogin('demo', 'demo123')">
          业务员 (demo)
        </el-button>
      </div>
    </el-card>
  </div>
</template>

<script setup lang="ts">
/**
 * 系统登录页：支持账号密码登录校验与三种数据权限角色的一键快捷体验登录。
 */
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import type { FormInstance, FormRules } from 'element-plus'
import { useAuthStore } from '../stores/auth'
import { resetDynamicRoutes } from '../router'

const router = useRouter()
const route = useRoute()
const authStore = useAuthStore()

const formRef = ref<FormInstance>()
const loading = ref(false)
const form = reactive({
  username: '',
  password: ''
})

const rules: FormRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

/** 填充演示账号并触发登录 */
function quickLogin(username: string, password: string) {
  form.username = username
  form.password = password
  handleSubmit()
}

/** 校验表单并提交登录请求，成功后跳转目标页面 */
async function handleSubmit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  loading.value = true
  try {
    await authStore.login(form.username, form.password)
    resetDynamicRoutes()
    const redirect = (route.query.redirect as string) || '/'
    router.replace(redirect)
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #0f172a 0%, #1e293b 55%, #0f172a 100%);
}

.login-card {
  width: 410px;
  border-radius: 12px;
}

.login-header {
  text-align: center;
  margin-bottom: 24px;
}

.logo-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 48px;
  height: 48px;
  border-radius: 12px;
  background: linear-gradient(135deg, #38bdf8, #2563eb);
  color: #ffffff;
  font-weight: 700;
  font-size: 20px;
  margin-bottom: 10px;
}

.login-header h1 {
  margin: 0;
  font-size: 22px;
  color: #0f172a;
}

.login-header p {
  margin: 6px 0 0;
  font-size: 13px;
  color: #64748b;
}

.demo-accounts {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: center;
}
</style>
