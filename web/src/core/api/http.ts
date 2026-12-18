/**
 * 统一 HTTP 请求封装模块：自动注入 Bearer 令牌、解包统一响应结构 R<T> 并集中处理鉴权过期与错误提示。
 */
import axios from 'axios'
import { ElMessage } from 'element-plus'

declare module 'axios' {
  export interface AxiosRequestConfig {
    /** 为 true 时跳过全局 ElMessage 错误提示，由调用方自行处理 */
    silentError?: boolean
  }
}

/** 后端统一响应包装结构 */
export interface ApiResponse<T = unknown> {
  /** 业务状态码（0 表示成功） */
  code: number
  /** 提示信息 */
  message: string
  /** 排障建议 */
  hint?: string
  /** 业务数据载荷 */
  data: T
  /** 时间戳 */
  timestamp: number
}

/** 分页列表返回结构 */
export interface PageResult<T> {
  /** 当前页记录 */
  records: T[]
  /** 总记录数 */
  total: number
  /** 当前页码 */
  page: number
  /** 每页条数 */
  size: number
}

const TOKEN_KEY = 'vibeboot_token'

/** 读取本地存储的登录令牌 */
export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY)
}

/** 持久化登录令牌至 localStorage */
export function setToken(token: string) {
  localStorage.setItem(TOKEN_KEY, token)
}

/** 清除本地登录令牌 */
export function clearToken() {
  localStorage.removeItem(TOKEN_KEY)
}

/** 全局 Axios 实例 */
export const http = axios.create({
  baseURL: '',
  timeout: 15000
})

http.interceptors.request.use((config) => {
  const token = getToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

http.interceptors.response.use(
  (response) => {
    const res = response.data as ApiResponse<unknown>
    if (res && typeof res.code === 'number') {
      if (res.code === 0) {
        return res.data as never
      }
      if (!response.config?.silentError) {
        ElMessage.error(res.message || '请求失败')
      }
      if (res.hint) {
        console.warn('[VibeBoot Hint]', res.hint)
      }
      return Promise.reject(new Error(res.message || 'Request failed'))
    }
    return response.data
  },
  (error) => {
    const status = error?.response?.status
    const payload = error?.response?.data as ApiResponse<unknown> | undefined
    const msg = payload?.message || error.message || '网络异常'
    if (payload?.hint) {
      console.warn('[VibeBoot Hint]', payload.hint)
    }
    if (status === 401) {
      clearToken()
      if (window.location.pathname !== '/login') {
        window.location.href = '/login'
      }
    }
    if (!error?.config?.silentError) {
      ElMessage.error(msg)
    }
    return Promise.reject(error)
  }
)
