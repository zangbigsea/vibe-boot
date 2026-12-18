/**
 * 认证与当前用户会话 API 接口模块。
 */
import { http } from './http'

/** 侧边栏动态菜单树节点 */
export interface MenuNode {
  id: number
  code: string
  title: string
  type: 'DIR' | 'MENU' | 'BUTTON'
  routePath?: string
  component?: string
  icon?: string
  orderNo: number
  children: MenuNode[]
}

/** 当前登录用户完整资料与权限菜单 */
export interface UserProfile {
  userId: number
  username: string
  nickname: string
  deptId: number
  dataScope: string
  roles: string[]
  permissions: string[]
  menus: MenuNode[]
}

/** 登录接口响应数据 */
export interface LoginResult {
  token: string
  userId: number
  username: string
  nickname: string
}

/** 认证相关接口集合 */
export const authApi = {
  /** 账号密码登录 */
  login(username: string, password: string) {
    return http.post<never, LoginResult>('/api/auth/login', { username, password })
  },
  /** 退出当前登录会话 */
  logout() {
    return http.post<never, void>('/api/auth/logout')
  },
  /** 获取当前登录用户信息及动态菜单树 */
  me() {
    return http.get<never, UserProfile>('/api/auth/me')
  }
}
