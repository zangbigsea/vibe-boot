/**
 * 系统管理核心 API 接口模块（用户、角色、部门、菜单、数据字典与审计日志）。
 */
import { http, type PageResult } from './http'

/** 系统用户信息 */
export interface SysUser {
  id: number
  username: string
  nickname: string
  deptId: number
  email?: string
  phone?: string
  status: string
  roleIds: number[]
  roleNames: string[]
  createdAt: string
  locked?: boolean
  lockRemainingSeconds?: number
}

/** 系统角色信息 */
export interface SysRole {
  id: number
  code: string
  name: string
  dataScope: string
  status: string
  remark?: string
  menuIds: number[]
}

/** 组织部门信息 */
export interface SysDept {
  id: number
  parentId: number
  name: string
  ancestors: string
  orderNo: number
  status: string
  createdAt?: string
}

/** 组织部门树节点 */
export interface DeptTreeNode extends SysDept {
  children: DeptTreeNode[]
}

/** 组织部门保存请求参数 */
export interface DeptSavePayload {
  parentId: number
  name: string
  orderNo: number
  status: string
}

/** 菜单与权限平铺节点 */
export interface SysMenu {
  id: number
  parentId: number
  code: string
  title: string
  type: string
  routePath?: string
  component?: string
  icon?: string
  permCode?: string
  orderNo: number
  visible: boolean
  createdAt?: string
}

/** 菜单权限树节点 */
export interface MenuTreeNode extends SysMenu {
  children: MenuTreeNode[]
}

/** 菜单与权限保存请求参数 */
export interface MenuSavePayload {
  parentId: number
  code: string
  title: string
  type: string
  routePath?: string
  component?: string
  icon?: string
  permCode?: string
  orderNo: number
  visible: boolean
}

/** 数据字典类型 */
export interface SysDictType {
  id: number
  code: string
  name: string
  status: string
  remark?: string
}

/** 数据字典明细项 */
export interface SysDictData {
  id: number
  dictCode: string
  label: string
  itemValue: string
  tagType?: string
  orderNo: number
  status: string
}

/** 操作审计日志记录 */
export interface SysAuditLog {
  id: number
  userId?: number
  username?: string
  action: string
  httpMethod?: string
  requestPath?: string
  status: number
  durationMs: number
  errorMsg?: string
  createdAt: string
}

/** 在线登录会话脱敏记录 */
export interface SysOnlineSession {
  sessionId: string
  userId: number
  username: string
  nickname: string
  deptId?: number
  deptName?: string
  ipAddress?: string
  browser?: string
  os?: string
  tokenMasked: string
  loginTime: string
  timeoutSeconds: number
  currentSession: boolean
}

/** 登录与会话安全日志记录 */
export interface SysLoginLog {
  id: number
  userId?: number
  username: string
  eventType: string
  status: string
  ipAddress?: string
  browser?: string
  os?: string
  userAgent?: string
  message?: string
  createdAt: string
}

/** 系统动态参数配置项 */
export interface SysConfig {
  id: number
  configKey: string
  configName: string
  configValue: string
  valueType: string
  configGroup: string
  builtIn: boolean
  isPublic: boolean
  remark?: string
  updatedAt?: string
}

/** 系统参数保存请求参数 */
export interface ConfigSavePayload {
  configKey: string
  configName: string
  configValue: string
  valueType: string
  configGroup: string
  isPublic: boolean
  remark?: string
}

/** 系统管理后台接口集合 */
export const systemApi = {
  /** 分页查询用户 */
  listUsers(params: { page: number; size: number; keyword?: string; status?: string }) {
    return http.get<never, PageResult<SysUser>>('/api/system/users', { params })
  },
  /** 新增用户 */
  createUser(data: Record<string, unknown>) {
    return http.post<never, SysUser>('/api/system/users', data)
  },
  /** 更新用户 */
  updateUser(id: number, data: Record<string, unknown>) {
    return http.put<never, SysUser>(`/api/system/users/${id}`, data)
  },
  /** 删除用户 */
  deleteUser(id: number) {
    return http.delete<never, void>(`/api/system/users/${id}`)
  },
  /** 管理员重置用户密码 */
  resetUserPassword(id: number, newPassword: string) {
    return http.put<never, void>(`/api/system/users/${id}/reset-password`, { newPassword })
  },
  /** 管理员解除用户登录锁定 */
  unlockUser(id: number) {
    return http.put<never, void>(`/api/system/users/${id}/unlock`)
  },
  /** 查询角色列表 */
  listRoles() {
    return http.get<never, SysRole[]>('/api/system/roles')
  },
  /** 新增角色 */
  createRole(data: Record<string, unknown>) {
    return http.post<never, SysRole>('/api/system/roles', data)
  },
  /** 更新角色 */
  updateRole(id: number, data: Record<string, unknown>) {
    return http.put<never, SysRole>(`/api/system/roles/${id}`, data)
  },
  /** 分配角色菜单权限 */
  assignRoleMenus(id: number, menuIds: number[]) {
    return http.put<never, SysRole>(`/api/system/roles/${id}/menus`, menuIds)
  },
  /** 删除角色 */
  deleteRole(id: number) {
    return http.delete<never, void>(`/api/system/roles/${id}`)
  },
  /** 查询部门平铺列表 */
  listDepts(params?: { keyword?: string; status?: string }) {
    return http.get<never, SysDept[]>('/api/system/depts', { params })
  },
  /** 获取部门树形结构 */
  getDeptTree(params?: { keyword?: string; status?: string }) {
    return http.get<never, DeptTreeNode[]>('/api/system/depts/tree', { params })
  },
  /** 新增部门 */
  createDept(data: DeptSavePayload) {
    return http.post<never, SysDept>('/api/system/depts', data)
  },
  /** 更新部门 */
  updateDept(id: number, data: DeptSavePayload) {
    return http.put<never, SysDept>(`/api/system/depts/${id}`, data)
  },
  /** 删除部门 */
  deleteDept(id: number) {
    return http.delete<never, void>(`/api/system/depts/${id}`)
  },
  /** 查询菜单平铺列表 */
  listMenus(params?: { keyword?: string; type?: string }) {
    return http.get<never, SysMenu[]>('/api/system/menus', { params })
  },
  /** 获取菜单权限树 */
  getMenuTree(params?: { keyword?: string; type?: string }) {
    return http.get<never, MenuTreeNode[]>('/api/system/menus/tree', { params })
  },
  /** 新增菜单或按钮权限 */
  createMenu(data: MenuSavePayload) {
    return http.post<never, SysMenu>('/api/system/menus', data)
  },
  /** 更新菜单或按钮权限 */
  updateMenu(id: number, data: MenuSavePayload) {
    return http.put<never, SysMenu>(`/api/system/menus/${id}`, data)
  },
  /** 删除菜单或按钮权限 */
  deleteMenu(id: number) {
    return http.delete<never, void>(`/api/system/menus/${id}`)
  },
  /** 查询字典类型列表 */
  listDictTypes() {
    return http.get<never, SysDictType[]>('/api/system/dicts/types')
  },
  /** 新增字典类型 */
  createDictType(data: Record<string, unknown>) {
    return http.post<never, SysDictType>('/api/system/dicts/types', data)
  },
  /** 按字典编码查询明细列表 */
  listDictItems(dictCode: string) {
    return http.get<never, SysDictData[]>(`/api/system/dicts/${dictCode}/items`)
  },
  /** 新增字典明细项 */
  createDictItem(dictCode: string, data: Record<string, unknown>) {
    return http.post<never, SysDictData>(`/api/system/dicts/${dictCode}/items`, data)
  },
  /** 更新字典明细项 */
  updateDictItem(id: number, data: Record<string, unknown>) {
    return http.put<never, SysDictData>(`/api/system/dicts/items/${id}`, data)
  },
  /** 删除字典明细项 */
  deleteDictItem(id: number) {
    return http.delete<never, void>(`/api/system/dicts/items/${id}`)
  },
  /** 分页查询操作审计日志 */
  listAuditLogs(params: { page: number; size: number; keyword?: string }) {
    return http.get<never, PageResult<SysAuditLog>>('/api/system/audit-logs', { params })
  },
  /** 获取允许匿名访问的公开站点配置 */
  getPublicConfigs() {
    return http.get<never, Record<string, string>>('/api/system/configs/public', { silentError: true })
  },
  /** 分页查询系统参数配置 */
  listConfigs(params: { page: number; size: number; keyword?: string; configGroup?: string }) {
    return http.get<never, PageResult<SysConfig>>('/api/system/configs', { params })
  },
  /** 新增系统参数配置 */
  createConfig(data: ConfigSavePayload) {
    return http.post<never, SysConfig>('/api/system/configs', data)
  },
  /** 修改系统参数配置 */
  updateConfig(id: number, data: ConfigSavePayload) {
    return http.put<never, SysConfig>(`/api/system/configs/${id}`, data)
  },
  /** 删除自定义系统参数 */
  deleteConfig(id: number) {
    return http.delete<never, void>(`/api/system/configs/${id}`)
  },
  /** 手动刷新系统参数内存缓存 */
  refreshConfigCache() {
    return http.post<never, void>('/api/system/configs/refresh-cache')
  },
  /** 分页查询在线登录会话 */
  listOnlineSessions(params: { page: number; size: number; keyword?: string }) {
    return http.get<never, PageResult<SysOnlineSession>>('/api/system/sessions', { params })
  },
  /** 强制下线指定在线会话 */
  kickoutSession(sessionId: string) {
    return http.delete<never, void>(`/api/system/sessions/${encodeURIComponent(sessionId)}`)
  },
  /** 强制下线指定用户的全部在线会话 */
  kickoutUserSessions(userId: number) {
    return http.delete<never, void>(`/api/system/sessions/user/${userId}`)
  },
  /** 分页查询登录与会话安全日志 */
  listLoginLogs(params: {
    page: number
    size: number
    keyword?: string
    status?: string
    eventType?: string
    startDate?: string
    endDate?: string
  }) {
    return http.get<never, PageResult<SysLoginLog>>('/api/system/login-logs', { params })
  }
}
