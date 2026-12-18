/**
 * 全局认证与权限状态 Store（Pinia）：维护登录令牌、用户资料、动态菜单与权限校验方法。
 */
import { defineStore } from 'pinia'
import { ref } from 'vue'
import { authApi, type MenuNode, type UserProfile } from '../api/auth'
import { clearToken, getToken, setToken } from '../api/http'

/** 认证状态管理 Store */
export const useAuthStore = defineStore('auth', () => {
  const token = ref<string | null>(getToken())
  const profile = ref<UserProfile | null>(null)
  const menus = ref<MenuNode[]>([])
  const loaded = ref(false)

  /** 判断当前登录用户是否拥有指定权限码（超级管理员拥有通配符 *） */
  function hasPerm(perm?: string) {
    if (!perm) return true
    const perms = profile.value?.permissions || []
    return perms.includes('*') || perms.includes(perm)
  }

  /** 执行登录并拉取用户资料与菜单 */
  async function login(username: string, password: string, captchaToken?: string) {
    const res = await authApi.login(username, password, captchaToken)
    token.value = res.token
    setToken(res.token)
    loaded.value = false
    await fetchMe()
  }

  /** 从后端拉取当前登录用户信息与可见菜单树 */
  async function fetchMe() {
    const me = await authApi.me()
    profile.value = me
    menus.value = me.menus || []
    loaded.value = true
    return me
  }

  /** 退出登录并清理本地状态 */
  async function logout() {
    try {
      await authApi.logout()
    } catch {
      // 忽略登出接口异常，确保本地令牌被清理
    } finally {
      clear()
    }
  }

  /** 清空内存与本地存储中的会话信息 */
  function clear() {
    token.value = null
    profile.value = null
    menus.value = []
    loaded.value = false
    clearToken()
  }

  return {
    token,
    profile,
    menus,
    loaded,
    hasPerm,
    login,
    fetchMe,
    logout,
    clear
  }
})
