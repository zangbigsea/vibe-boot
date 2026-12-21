<template>
  <div class="page-card">
    <div class="section-title">
      <el-icon><Search /></el-icon>
      <span>查询条件</span>
    </div>
    <el-form :inline="true" :model="query" class="filter-bar">
      <el-form-item label="菜单关键字">
        <el-input
          v-model="query.keyword"
          placeholder="请输入菜单名称、编码或权限标识"
          clearable
          style="width: 270px"
          @keyup.enter="handleSearch"
        />
      </el-form-item>
      <el-form-item label="节点类型">
        <el-select v-model="query.type" placeholder="请选择节点类型" clearable style="width: 150px">
          <el-option label="目录 (DIR)" value="DIR" />
          <el-option label="菜单 (MENU)" value="MENU" />
          <el-option label="按钮 (BUTTON)" value="BUTTON" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="handleSearch">查询</el-button>
        <el-button icon="RefreshRight" @click="handleReset">重置</el-button>
      </el-form-item>
    </el-form>

    <div class="section-title">
      <el-icon><List /></el-icon>
      <span>数据列表</span>
    </div>
    <div class="toolbar-bar">
      <el-button v-perm="'system:menu:create'" size="small" type="primary" icon="Plus" @click="openCreate(0)">
        新增菜单
      </el-button>
      <el-button size="small" icon="Sort" @click="toggleExpandAll">
        {{ expandAll ? '全部折叠' : '全部展开' }}
      </el-button>
    </div>

    <el-table
      :key="tableKey"
      :data="treeData"
      v-loading="loading"
      row-key="id"
      :default-expand-all="expandAll"
      :tree-props="{ children: 'children' }"
      border
      stripe
    >
      <el-table-column label="菜单名称" min-width="210" align="left" fixed="left" show-overflow-tooltip>
        <template #default="{ row }">
          <span class="menu-title-cell">
            <el-icon v-if="row.icon" class="menu-icon"><component :is="row.icon" /></el-icon>
            <span>{{ row.title }}</span>
          </span>
        </template>
      </el-table-column>
      <el-table-column label="类型" width="90" align="center">
        <template #default="{ row }">
          <el-tag :type="typeTagStyle(row.type)" size="small">
            {{ typeLabel(row.type) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="code" label="唯一编码" min-width="150" align="left" show-overflow-tooltip />
      <el-table-column label="权限标识" min-width="160" align="left" show-overflow-tooltip>
        <template #default="{ row }">
          {{ row.permCode || '-' }}
        </template>
      </el-table-column>
      <el-table-column label="路由路径" min-width="150" align="left" show-overflow-tooltip>
        <template #default="{ row }">
          {{ row.routePath || '-' }}
        </template>
      </el-table-column>
      <el-table-column label="组件路径" min-width="190" align="left" show-overflow-tooltip>
        <template #default="{ row }">
          {{ row.component || '-' }}
        </template>
      </el-table-column>
      <el-table-column prop="orderNo" label="排序" width="75" align="right" />
      <el-table-column label="可见" width="90" align="center">
        <template #default="{ row }">
          <span v-if="row.type === 'BUTTON'">-</span>
          <span v-else class="status-dot-wrap">
            <span class="status-dot" :class="row.visible ? 'status-dot--active' : 'status-dot--inactive'" />
            <span>{{ row.visible ? '显示' : '隐藏' }}</span>
          </span>
        </template>
      </el-table-column>
      <el-table-column label="操作" :width="ACTION_COL_WIDTH_DOUBLE" align="center" fixed="right">
        <template #default="{ row }">
          <el-button v-perm="'system:menu:update'" size="small" link type="primary" icon="Edit" @click="openEdit(row)">
            编辑
          </el-button>
          <el-dropdown trigger="click" @command="(cmd: string) => handleRowCommand(cmd, row)">
            <el-button size="small" link type="primary">
              更多<el-icon class="el-icon--right"><ArrowDown /></el-icon>
            </el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item
                  v-if="row.type !== 'BUTTON'"
                  command="addChild"
                  :disabled="!authStore.hasPerm('system:menu:create')"
                >
                  新增下级
                </el-dropdown-item>
                <el-dropdown-item
                  command="delete"
                  :divided="row.type !== 'BUTTON'"
                  :disabled="isProtectedMenu(row.code) || !authStore.hasPerm('system:menu:delete')"
                >
                  <span :style="isProtectedMenu(row.code) ? '' : 'color: #ef4444'">删除</span>
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog
      v-model="dialogVisible"
      :title="editingId ? '编辑菜单权限' : '新增菜单权限'"
      width="720px"
      :close-on-press-escape="true"
    >
      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-width="92px"
        label-position="left"
        require-asterisk-position="right"
      >
        <el-divider content-position="left">基础配置</el-divider>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="节点类型" prop="type">
              <el-radio-group v-model="form.type" @change="handleTypeChange">
                <el-radio-button value="DIR">目录</el-radio-button>
                <el-radio-button value="MENU">菜单</el-radio-button>
                <el-radio-button value="BUTTON" :disabled="editingHasChildren">按钮</el-radio-button>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="上级节点" prop="parentId">
              <el-tree-select
                v-model="form.parentId"
                :data="menuSelectOptions"
                node-key="id"
                :props="{ value: 'id', label: 'title', children: 'children', disabled: 'disabled' }"
                check-strictly
                default-expand-all
                placeholder="请选择上级节点"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="节点名称" prop="title">
              <el-input v-model="form.title" placeholder="请输入菜单或按钮名称" maxlength="100" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="唯一编码" prop="code">
              <el-input
                v-model="form.code"
                :readonly="Boolean(editingId)"
                placeholder="请输入唯一编码（如 system_reports）"
                maxlength="100"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="显示排序" prop="orderNo">
              <el-input-number v-model="form.orderNo" :min="0" placeholder="请输入排序号" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col v-if="form.type !== 'BUTTON'" :span="12">
            <el-form-item label="菜单图标" prop="icon">
              <el-select
                v-model="form.icon"
                placeholder="请选择图标名称"
                filterable
                allow-create
                clearable
                style="width: 100%"
              >
                <template #prefix>
                  <el-icon v-if="form.icon"><component :is="form.icon" /></el-icon>
                </template>
                <el-option v-for="iconName in ICON_OPTIONS" :key="iconName" :label="iconName" :value="iconName">
                  <div class="icon-option">
                    <el-icon><component :is="iconName" /></el-icon>
                    <span>{{ iconName }}</span>
                  </div>
                </el-option>
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>

        <el-divider content-position="left">路由与权限</el-divider>
        <el-row :gutter="16">
          <el-col v-if="form.type !== 'BUTTON'" :span="12">
            <el-form-item label="路由路径" prop="routePath" :required="form.type === 'MENU'">
              <el-input v-model="form.routePath" placeholder="请输入路由路径（如 /system/depts）" maxlength="200" />
            </el-form-item>
          </el-col>
          <el-col v-if="form.type === 'MENU'" :span="12">
            <el-form-item label="组件路径" prop="component">
              <el-input
                v-model="form.component"
                placeholder="请输入组件路径（如 core/views/system/DeptManageView）"
                maxlength="200"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="权限标识" prop="permCode" :required="form.type === 'BUTTON'">
              <el-input v-model="form.permCode" placeholder="请输入权限标识（如 system:dept:create）" maxlength="100" />
            </el-form-item>
          </el-col>
          <el-col v-if="form.type !== 'BUTTON'" :span="12">
            <el-form-item label="侧边栏可见" prop="visible">
              <el-switch v-model="form.visible" active-text="显示" inactive-text="隐藏" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">关闭</el-button>
        <el-button type="primary" :loading="saving" @click="saveMenu">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
/**
 * 系统菜单管理页面：支持目录、菜单与按钮权限的树形浏览、过滤、增删改与动态侧边栏联动刷新。
 */
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { systemApi, type MenuTreeNode } from '../../api/system'
import { ACTION_COL_WIDTH_DOUBLE } from '../../constants/ui'
import { syncMenuRoutes } from '../../router'
import { useAuthStore } from '../../stores/auth'
import { uiNotify } from '../../utils/notify'

/** 上级菜单下拉树选项节点结构 */
interface MenuSelectOption {
  id: number
  title: string
  disabled?: boolean
  children?: MenuSelectOption[]
}

/** 内置常用 Element Plus 图标名称集合（全本地离线可用） */
const ICON_OPTIONS = [
  'HomeFilled',
  'Setting',
  'User',
  'Avatar',
  'OfficeBuilding',
  'Menu',
  'Collection',
  'Tickets',
  'List',
  'Document',
  'DataAnalysis',
  'PieChart',
  'TrendCharts',
  'Goods',
  'ShoppingCart',
  'Files',
  'Folder',
  'Lock',
  'Key',
  'Bell',
  'Calendar',
  'Monitor',
  'Tools',
  'Grid'
]

/** 受保护的核心内置菜单编码集合 */
const PROTECTED_CODES = new Set(['home', 'system_menus'])

const authStore = useAuthStore()
const loading = ref(false)
const saving = ref(false)
const expandAll = ref(true)
const tableKey = ref(0)
const treeData = ref<MenuTreeNode[]>([])
const fullTreeData = ref<MenuTreeNode[]>([])

const query = reactive({ keyword: '', type: '' })
const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const editingHasChildren = ref(false)
const formRef = ref<FormInstance>()

const form = reactive({
  parentId: 0,
  code: '',
  title: '',
  type: 'MENU',
  routePath: '',
  component: '',
  icon: '',
  permCode: '',
  orderNo: 0,
  visible: true
})

/** 稳定校验规则：通过 validator 按节点类型动态校验路由路径与权限标识 */
const rules: FormRules = {
  type: [{ required: true, message: '请选择节点类型', trigger: 'change' }],
  parentId: [{ required: true, message: '请选择上级节点', trigger: 'change' }],
  title: [{ required: true, whitespace: true, message: '请输入节点名称', trigger: 'blur' }],
  code: [{ required: true, whitespace: true, message: '请输入唯一编码', trigger: 'blur' }],
  routePath: [
    {
      validator: (_rule, value: string, callback) => {
        if (form.type === 'MENU' && (!value || !value.trim())) {
          callback(new Error('请输入路由路径'))
          return
        }
        callback()
      },
      trigger: 'blur'
    }
  ],
  permCode: [
    {
      validator: (_rule, value: string, callback) => {
        if (form.type === 'BUTTON' && (!value || !value.trim())) {
          callback(new Error('请输入权限标识'))
          return
        }
        callback()
      },
      trigger: 'blur'
    }
  ]
}

/** 上级节点下拉选项树（过滤按钮节点，编辑时禁用自身及子孙节点） */
const menuSelectOptions = computed<MenuSelectOption[]>(() => [
  {
    id: 0,
    title: '顶级节点',
    children: mapMenuSelectTree(fullTreeData.value, editingId.value, false)
  }
])

/** 递归组装上级节点下拉树选项 */
function mapMenuSelectTree(nodes: MenuTreeNode[], targetId: number | null, disableBranch: boolean): MenuSelectOption[] {
  return nodes
    .filter((node) => node.type !== 'BUTTON')
    .map((node) => {
      const isSelfOrChild = disableBranch || (targetId !== null && node.id === targetId)
      const children = node.children?.length ? mapMenuSelectTree(node.children, targetId, isSelfOrChild) : []
      return {
        id: node.id,
        title: node.title,
        disabled: isSelfOrChild,
        children: children.length > 0 ? children : undefined
      }
    })
}

/** 获取节点类型中文标签 */
function typeLabel(type: string) {
  if (type === 'DIR') return '目录'
  if (type === 'MENU') return '菜单'
  if (type === 'BUTTON') return '按钮'
  return type || '-'
}

/** 获取节点类型对应的 Tag 颜色样式 */
function typeTagStyle(type: string): 'info' | 'primary' | 'warning' {
  if (type === 'DIR') return 'info'
  if (type === 'MENU') return 'primary'
  return 'warning'
}

/** 判断是否为受保护的核心内置菜单 */
function isProtectedMenu(code: string) {
  return PROTECTED_CODES.has(code)
}

/** 加载菜单权限树（同时缓存全量树用于弹窗上级选择器） */
async function loadData() {
  loading.value = true
  try {
    const hasFilter = Boolean(query.keyword.trim() || query.type)
    if (hasFilter) {
      const [filtered, full] = await Promise.all([
        systemApi.getMenuTree({
          keyword: query.keyword.trim() || undefined,
          type: query.type || undefined
        }),
        systemApi.getMenuTree()
      ])
      treeData.value = filtered
      fullTreeData.value = full
    } else {
      const full = await systemApi.getMenuTree()
      treeData.value = full
      fullTreeData.value = full
    }
  } finally {
    loading.value = false
  }
}

/** 触发条件查询 */
function handleSearch() {
  loadData()
}

/** 重置筛选条件并重新加载 */
function handleReset() {
  query.keyword = ''
  query.type = ''
  loadData()
}

/** 切换全部展开/折叠状态 */
function toggleExpandAll() {
  expandAll.value = !expandAll.value
  tableKey.value += 1
}

/** 节点类型切换时联动默认值并清理关联字段校验状态 */
async function handleTypeChange(newType: string | number | boolean | undefined) {
  if (newType === 'BUTTON') {
    form.visible = false
  } else if (!editingId.value) {
    form.visible = true
  }
  await nextTick()
  formRef.value?.clearValidate(['routePath', 'permCode'])
}

/** 打开新增菜单或按钮弹窗 */
async function openCreate(parentId = 0, defaultType = 'MENU') {
  editingId.value = null
  editingHasChildren.value = false
  Object.assign(form, {
    parentId,
    code: '',
    title: '',
    type: defaultType,
    routePath: '',
    component: '',
    icon: defaultType === 'BUTTON' ? '' : 'Document',
    permCode: '',
    orderNo: 0,
    visible: defaultType !== 'BUTTON'
  })
  dialogVisible.value = true
  await nextTick()
  formRef.value?.clearValidate()
}

/** 打开编辑菜单弹窗并回填选中节点信息 */
async function openEdit(row: MenuTreeNode) {
  editingId.value = row.id
  editingHasChildren.value = Boolean(row.children?.length)
  Object.assign(form, {
    parentId: row.parentId ?? 0,
    code: row.code,
    title: row.title,
    type: row.type,
    routePath: row.routePath || '',
    component: row.component || '',
    icon: row.icon || '',
    permCode: row.permCode || '',
    orderNo: row.orderNo ?? 0,
    visible: Boolean(row.visible)
  })
  dialogVisible.value = true
  await nextTick()
  formRef.value?.clearValidate()
}

/** 处理行内「更多」下拉菜单命令 */
function handleRowCommand(cmd: string, row: MenuTreeNode) {
  if (cmd === 'addChild') {
    const childDefaultType = row.type === 'DIR' ? 'MENU' : 'BUTTON'
    openCreate(row.id, childDefaultType)
  } else if (cmd === 'delete') {
    confirmDelete(row)
  }
}

/** 刷新当前用户可见菜单并同步动态路由 */
async function refreshSessionMenus() {
  const me = await authStore.fetchMe()
  syncMenuRoutes(me.menus || [])
}

/** 校验并保存菜单权限配置 */
async function saveMenu() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return

  saving.value = true
  try {
    const isButton = form.type === 'BUTTON'
    const payload = {
      parentId: form.parentId ?? 0,
      code: form.code.trim(),
      title: form.title.trim(),
      type: form.type,
      routePath: isButton ? undefined : form.routePath.trim() || undefined,
      component: form.type === 'MENU' ? form.component.trim() || undefined : undefined,
      icon: isButton ? undefined : form.icon.trim() || undefined,
      permCode: form.permCode.trim() || undefined,
      orderNo: form.orderNo ?? 0,
      visible: isButton ? false : form.visible
    }
    if (editingId.value) {
      await systemApi.updateMenu(editingId.value, payload)
    } else {
      await systemApi.createMenu(payload)
    }
    uiNotify.success('保存成功')
    dialogVisible.value = false
    await loadData()
    await refreshSessionMenus()
  } catch {
    return
  } finally {
    saving.value = false
  }
}

/** 二次确认后删除指定菜单或按钮权限节点 */
async function confirmDelete(row: MenuTreeNode) {
  if (isProtectedMenu(row.code)) {
    uiNotify.warn('核心内置菜单不可删除')
    return
  }
  try {
    await ElMessageBox.confirm(`确定要删除节点「${row.title}」吗？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '确定删除',
      cancelButtonText: '取消'
    })
  } catch {
    return
  }
  try {
    await systemApi.deleteMenu(row.id)
    uiNotify.success('已删除')
    await loadData()
    await refreshSessionMenus()
  } catch {
    return
  }
}

onMounted(loadData)
</script>

<style scoped>
.menu-title-cell {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.menu-icon {
  color: #475569;
  font-size: 14px;
}

.icon-option {
  display: flex;
  align-items: center;
  gap: 8px;
}
</style>
