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
  orderNo: number
  status: string
}

/** 菜单权限树节点 */
export interface MenuTreeNode {
  id: number
  code: string
  title: string
  type: string
  permCode?: string
  children: MenuTreeNode[]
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
  /** 查询部门列表 */
  listDepts() {
    return http.get<never, SysDept[]>('/api/system/depts')
  },
  /** 获取菜单权限树 */
  getMenuTree() {
    return http.get<never, MenuTreeNode[]>('/api/system/menus/tree')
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
  }
}
