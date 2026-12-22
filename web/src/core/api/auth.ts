/**
 * 认证、登录图像验证码与当前用户会话 API 接口模块。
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
  email?: string
  phone?: string
}

/** 登录接口响应数据 */
export interface LoginResult {
  token: string
  userId: number
  username: string
  nickname: string
}

/** 登录图像验证码开关配置 */
export interface CaptchaConfig {
  enabled: boolean
}

/** Tianai 行为图像验证码挑战数据 */
export interface ImageCaptchaChallenge {
  id: string
  type: string
  backgroundImage: string
  templateImage?: string
  backgroundImageWidth?: number
  backgroundImageHeight?: number
  templateImageWidth?: number
  templateImageHeight?: number
  data?: unknown
}

/** 行为图像验证码校验结果 */
export interface CaptchaVerifyResult {
  challengeId: string
  token: string
}

/** 认证相关接口集合 */
export const authApi = {
  /** 获取登录图像验证码开关状态 */
  getCaptchaConfig(silent = false) {
    return http.get<never, CaptchaConfig>('/api/auth/captcha/config', { silentError: silent })
  },
  /** 生成随机题型行为图像验证码 */
  generateCaptcha() {
    return http.post<never, ImageCaptchaChallenge>('/api/auth/captcha/generate', undefined, {
      silentError: true
    })
  },
  /** 校验行为图像验证码轨迹 */
  verifyCaptcha(id: string, data: unknown) {
    return http.post<never, CaptchaVerifyResult>(
      '/api/auth/captcha/verify',
      { id, data },
      { silentError: true }
    )
  },
  /** 账号密码登录（开启验证码时附带一次性授权凭证） */
  login(username: string, password: string, captchaToken?: string) {
    return http.post<never, LoginResult>('/api/auth/login', {
      username,
      password,
      captchaToken: captchaToken || undefined
    })
  },
  /** 退出当前登录会话 */
  logout() {
    return http.post<never, void>('/api/auth/logout')
  },
  /** 获取当前登录用户信息及动态菜单树 */
  me() {
    return http.get<never, UserProfile>('/api/auth/me')
  },
  /** 更新当前登录用户个人资料 */
  updateProfile(data: { nickname: string; email?: string; phone?: string }) {
    return http.put<never, UserProfile>('/api/auth/profile', data)
  },
  /** 修改当前登录用户密码 */
  changePassword(data: { oldPassword: string; newPassword: string }) {
    return http.put<never, void>('/api/auth/password', data)
  }
}
