<template>
  <div class="page-card">
    <div class="section-title">
      <el-icon><Search /></el-icon>
      <span>查询条件</span>
    </div>
    <el-form :inline="true" :model="query" class="filter-bar">
      <el-form-item label="角色关键字">
        <el-input
          v-model="query.keyword"
          placeholder="请输入角色编码或名称"
          clearable
          style="width: 220px"
          @keyup.enter="handleSearch"
        />
      </el-form-item>
      <el-form-item label="数据范围">
        <el-select v-model="query.dataScope" placeholder="请选择数据范围" clearable style="width: 170px">
          <el-option v-for="opt in dataScopeOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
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
      <el-button v-perm="'system:role:create'" size="small" type="primary" icon="Plus" @click="openCreate">
        新增角色
      </el-button>
    </div>

    <el-table :data="pagedRoles" v-loading="loading" row-key="id" border stripe>
      <el-table-column prop="id" label="ID" width="70" align="center" />
      <el-table-column prop="code" label="角色编码" width="160" align="left" />
      <el-table-column prop="name" label="角色名称" width="150" align="left" />
      <el-table-column label="数据权限范围" width="170" align="center">
        <template #default="{ row }">
          <el-tag effect="plain" size="small">{{ dataScopeLabel(row.dataScope) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="备注" min-width="200" align="left" show-overflow-tooltip>
        <template #default="{ row }">
          {{ row.remark || '-' }}
        </template>
      </el-table-column>
      <el-table-column label="操作" :width="ACTION_COL_WIDTH_DOUBLE" align="center" fixed="right">
        <template #default="{ row }">
          <el-button v-perm="'system:role:update'" size="small" link type="primary" icon="Edit" @click="openEdit(row)">
            编辑权限
          </el-button>
          <el-popconfirm
            v-if="row.code !== 'SUPER_ADMIN'"
            title="确定删除该角色？"
            @confirm="handleDelete(row.id)"
          >
            <template #reference>
              <el-button v-perm="'system:role:delete'" size="small" link type="danger" icon="Delete">
                删除
              </el-button>
            </template>
          </el-popconfirm>
        </template>
      </el-table-column>
    </el-table>

    <div class="pagination-bar">
      <el-pagination
        v-model:current-page="query.page"
        v-model:page-size="query.size"
        :page-sizes="PAGE_SIZE_OPTIONS"
        :total="filteredRoles.length"
        :layout="PAGINATION_LAYOUT"
        @size-change="handleSizeChange"
      />
    </div>

    <el-dialog
      v-model="dialogVisible"
      :title="editingId ? '编辑角色与权限' : '新增角色'"
      width="680px"
      :close-on-press-escape="true"
    >
      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-width="96px"
        label-position="left"
        require-asterisk-position="right"
      >
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="角色编码" prop="code">
              <el-input
                v-model="form.code"
                :readonly="Boolean(editingId)"
                placeholder="如 DEPT_MANAGER"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="角色名称" prop="name">
              <el-input v-model="form.name" placeholder="请输入角色名称" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="数据范围" prop="dataScope">
              <el-select v-model="form.dataScope" placeholder="请选择数据权限范围" style="width: 100%">
                <el-option v-for="opt in dataScopeOptions" :key="opt.value" :label="`${opt.label} (${opt.value})`" :value="opt.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="备注">
              <el-input v-model="form.remark" placeholder="请输入角色备注" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="菜单与权限">
              <el-tree
                ref="treeRef"
                :data="menuTree"
                node-key="id"
                show-checkbox
                default-expand-all
                :props="{ label: 'title', children: 'children' }"
                style="width: 100%; max-height: 260px; overflow-y: auto; border: 1px solid #e2e8f0; border-radius: 6px; padding: 8px"
              />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">关闭</el-button>
        <el-button type="primary" :loading="saving" @click="saveRole">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
/**
 * 系统角色管理页面：支持角色维护、数据权限范围设置与菜单按钮权限树形勾选。
 */
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import type { ElTree, FormInstance, FormRules } from 'element-plus'
import { systemApi, type MenuTreeNode, type SysRole } from '../../api/system'
import {
  ACTION_COL_WIDTH_DOUBLE,
  DEFAULT_PAGE,
  DEFAULT_PAGE_SIZE,
  PAGE_SIZE_OPTIONS,
  PAGINATION_LAYOUT
} from '../../constants/ui'
import { uiNotify } from '../../utils/notify'

const dataScopeOptions = [
  { label: '全部数据', value: 'ALL' },
  { label: '本部门及下级', value: 'DEPT_AND_CHILD' },
  { label: '仅本部门', value: 'DEPT' },
  { label: '仅本人', value: 'SELF' }
]

const loading = ref(false)
const saving = ref(false)
const roles = ref<SysRole[]>([])
const menuTree = ref<MenuTreeNode[]>([])
const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const treeRef = ref<InstanceType<typeof ElTree>>()
const formRef = ref<FormInstance>()

const query = reactive({
  page: DEFAULT_PAGE,
  size: DEFAULT_PAGE_SIZE,
  keyword: '',
  dataScope: ''
})

const form = reactive({
  code: '',
  name: '',
  dataScope: 'SELF',
  remark: ''
})

const rules: FormRules = {
  code: [{ required: true, whitespace: true, message: '请输入角色编码', trigger: 'blur' }],
  name: [{ required: true, whitespace: true, message: '请输入角色名称', trigger: 'blur' }],
  dataScope: [{ required: true, message: '请选择数据权限范围', trigger: 'change' }]
}

/** 根据数据权限范围编码翻译中文展示标签 */
function dataScopeLabel(code?: string): string {
  if (!code) return '-'
  return dataScopeOptions.find((opt) => opt.value === code)?.label || code
}

/** 按关键字和数据权限范围过滤后的角色列表 */
const filteredRoles = computed(() => {
  const kw = query.keyword.trim().toLowerCase()
  return roles.value.filter((r) => {
    const matchKw = !kw || r.code.toLowerCase().includes(kw) || r.name.toLowerCase().includes(kw)
    const matchScope = !query.dataScope || r.dataScope === query.dataScope
    return matchKw && matchScope
  })
})

/** 当前页展示的角色切片 */
const pagedRoles = computed(() => {
  const start = (query.page - 1) * query.size
  return filteredRoles.value.slice(start, start + query.size)
})

/** 执行查询并回到第一页 */
function handleSearch() {
  query.page = DEFAULT_PAGE
}

/** 切换每页条数时回到第一页 */
function handleSizeChange() {
  query.page = DEFAULT_PAGE
}

/** 重置筛选条件并回到第一页 */
function handleReset() {
  query.keyword = ''
  query.dataScope = ''
  query.page = DEFAULT_PAGE
}

/** 加载角色列表与菜单权限树 */
async function loadData() {
  loading.value = true
  try {
    const [roleList, tree] = await Promise.all([systemApi.listRoles(), systemApi.getMenuTree()])
    roles.value = roleList
    menuTree.value = tree
  } finally {
    loading.value = false
  }
}

/** 打开新增角色弹窗并清空树勾选状态 */
async function openCreate() {
  editingId.value = null
  Object.assign(form, { code: '', name: '', dataScope: 'SELF', remark: '' })
  dialogVisible.value = true
  await nextTick()
  formRef.value?.clearValidate()
  treeRef.value?.setCheckedKeys([])
}

/** 打开编辑角色弹窗并回显已授权菜单节点 */
async function openEdit(row: SysRole) {
  editingId.value = row.id
  Object.assign(form, {
    code: row.code,
    name: row.name,
    dataScope: row.dataScope,
    remark: row.remark || ''
  })
  dialogVisible.value = true
  await nextTick()
  formRef.value?.clearValidate()
  treeRef.value?.setCheckedKeys(row.menuIds || [])
}

/** 保存角色基础信息及勾选的菜单权限集合 */
async function saveRole() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return

  saving.value = true
  try {
    const checked = (treeRef.value?.getCheckedKeys(false) as number[]) || []
    const half = (treeRef.value?.getHalfCheckedKeys() as number[]) || []
    const menuIds = Array.from(new Set([...checked, ...half]))

    const payload = {
      ...form,
      code: form.code.trim(),
      name: form.name.trim(),
      menuIds
    }
    if (editingId.value) {
      await systemApi.updateRole(editingId.value, payload)
    } else {
      await systemApi.createRole(payload)
    }
    uiNotify.success('保存成功')
    dialogVisible.value = false
    await loadData()
  } catch {
    return
  } finally {
    saving.value = false
  }
}

/** 删除指定角色 */
async function handleDelete(id: number) {
  try {
    await systemApi.deleteRole(id)
    uiNotify.success('已删除')
    await loadData()
  } catch {
    return
  }
}

onMounted(loadData)
</script>
