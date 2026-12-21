<template>
  <div class="page-card">
    <div class="section-title">
      <el-icon><Search /></el-icon>
      <span>查询条件</span>
    </div>
    <el-form :inline="true" :model="query" class="filter-bar">
      <el-form-item label="部门名称">
        <el-input
          v-model="query.keyword"
          placeholder="请输入部门名称"
          clearable
          style="width: 220px"
          @keyup.enter="handleSearch"
        />
      </el-form-item>
      <el-form-item label="部门状态">
        <el-select v-model="query.status" placeholder="请选择部门状态" clearable style="width: 150px">
          <el-option v-for="d in statusOptions" :key="d.itemValue" :label="d.label" :value="d.itemValue" />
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
      <el-button v-perm="'system:dept:create'" size="small" type="primary" icon="Plus" @click="openCreate(0)">
        新增部门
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
      <el-table-column prop="name" label="部门名称" min-width="220" align="left" show-overflow-tooltip />
      <el-table-column prop="orderNo" label="排序" width="90" align="right" />
      <el-table-column label="状态" width="100" align="center">
        <template #default="{ row }">
          <span class="status-dot-wrap">
            <span
              class="status-dot"
              :class="row.status === 'ACTIVE' ? 'status-dot--active' : 'status-dot--inactive'"
            />
            <span>{{ statusLabel(row.status) }}</span>
          </span>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" :width="DATETIME_COL_WIDTH" align="center">
        <template #default="{ row }">
          {{ row.createdAt || '-' }}
        </template>
      </el-table-column>
      <el-table-column label="操作" :width="ACTION_COL_WIDTH_DOUBLE" align="center" fixed="right">
        <template #default="{ row }">
          <el-button v-perm="'system:dept:update'" size="small" link type="primary" icon="Edit" @click="openEdit(row)">
            编辑
          </el-button>
          <el-dropdown trigger="click" @command="(cmd: string) => handleRowCommand(cmd, row)">
            <el-button size="small" link type="primary">
              更多<el-icon class="el-icon--right"><ArrowDown /></el-icon>
            </el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="addChild" :disabled="!authStore.hasPerm('system:dept:create')">
                  新增下级
                </el-dropdown-item>
                <el-dropdown-item command="delete" divided :disabled="!authStore.hasPerm('system:dept:delete')">
                  <span style="color: #ef4444">删除</span>
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog
      v-model="dialogVisible"
      :title="editingId ? '编辑部门' : '新增部门'"
      width="640px"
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
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="上级部门" prop="parentId">
              <el-tree-select
                v-model="form.parentId"
                :data="deptSelectOptions"
                node-key="id"
                :props="{ value: 'id', label: 'name', children: 'children', disabled: 'disabled' }"
                check-strictly
                default-expand-all
                placeholder="请选择上级部门"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="部门名称" prop="name">
              <el-input v-model="form.name" placeholder="请输入部门名称" maxlength="100" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="显示排序" prop="orderNo">
              <el-input-number v-model="form.orderNo" :min="0" placeholder="请输入排序号" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="部门状态" prop="status">
              <el-radio-group v-model="form.status">
                <el-radio v-for="d in statusOptions" :key="d.itemValue" :value="d.itemValue">
                  {{ d.label }}
                </el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">关闭</el-button>
        <el-button type="primary" :loading="saving" @click="saveDept">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
/**
 * 系统部门管理页面：提供组织架构树形展示、按名称与状态筛选、展开/折叠及增删改维护。
 */
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { systemApi, type DeptTreeNode, type SysDictData } from '../../api/system'
import { ACTION_COL_WIDTH_DOUBLE, DATETIME_COL_WIDTH } from '../../constants/ui'
import { useAuthStore } from '../../stores/auth'
import { uiNotify } from '../../utils/notify'

/** 上级部门下拉树选项节点结构 */
interface DeptSelectOption {
  id: number
  name: string
  disabled?: boolean
  children?: DeptSelectOption[]
}

const authStore = useAuthStore()
const loading = ref(false)
const saving = ref(false)
const expandAll = ref(true)
const tableKey = ref(0)
const treeData = ref<DeptTreeNode[]>([])
const fullTreeData = ref<DeptTreeNode[]>([])
const statusDict = ref<SysDictData[]>([])

const query = reactive({ keyword: '', status: '' })
const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const formRef = ref<FormInstance>()

const form = reactive({
  parentId: 0,
  name: '',
  orderNo: 0,
  status: 'ACTIVE'
})

const rules: FormRules = {
  parentId: [{ required: true, message: '请选择上级部门', trigger: 'change' }],
  name: [{ required: true, message: '请输入部门名称', trigger: 'blur' }],
  status: [{ required: true, message: '请选择部门状态', trigger: 'change' }]
}

/** 部门状态选项列表（优先使用字典配置，无数据时提供基础兜底） */
const statusOptions = computed<SysDictData[]>(() => {
  if (statusDict.value.length > 0) {
    return statusDict.value
  }
  return [
    { id: 1, dictCode: 'sys_common_status', label: '启用', itemValue: 'ACTIVE', orderNo: 1, status: 'ACTIVE' },
    { id: 2, dictCode: 'sys_common_status', label: '停用', itemValue: 'DISABLED', orderNo: 2, status: 'ACTIVE' }
  ]
})

/** 上级部门下拉树数据（编辑时自动禁用当前部门及其全部子孙节点） */
const deptSelectOptions = computed<DeptSelectOption[]>(() => [
  {
    id: 0,
    name: '顶级部门',
    children: mapSelectTree(fullTreeData.value, editingId.value, false)
  }
])

/** 递归构建上级部门下拉选项并标记不可选分支 */
function mapSelectTree(nodes: DeptTreeNode[], targetId: number | null, disableBranch: boolean): DeptSelectOption[] {
  return nodes.map((node) => {
    const isSelfOrChild = disableBranch || (targetId !== null && node.id === targetId)
    return {
      id: node.id,
      name: node.name,
      disabled: isSelfOrChild,
      children: node.children?.length ? mapSelectTree(node.children, targetId, isSelfOrChild) : undefined
    }
  })
}

/** 根据状态编码翻译字典中文标签 */
function statusLabel(val?: string) {
  if (!val) return '-'
  return statusOptions.value.find((d) => d.itemValue === val)?.label || val
}

/** 加载部门树形数据（同时刷新弹窗可用的完整部门树） */
async function loadData() {
  loading.value = true
  try {
    const hasFilter = Boolean(query.keyword.trim() || query.status)
    if (hasFilter) {
      const [filtered, full] = await Promise.all([
        systemApi.getDeptTree({
          keyword: query.keyword.trim() || undefined,
          status: query.status || undefined
        }),
        systemApi.getDeptTree()
      ])
      treeData.value = filtered
      fullTreeData.value = full
    } else {
      const full = await systemApi.getDeptTree()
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
  query.status = ''
  loadData()
}

/** 切换全部展开/全部折叠状态 */
function toggleExpandAll() {
  expandAll.value = !expandAll.value
  tableKey.value += 1
}

/** 打开新增部门弹窗 */
async function openCreate(parentId = 0) {
  editingId.value = null
  Object.assign(form, {
    parentId,
    name: '',
    orderNo: 0,
    status: 'ACTIVE'
  })
  dialogVisible.value = true
  await nextTick()
  formRef.value?.clearValidate()
}

/** 打开编辑部门弹窗并回填原部门数据 */
async function openEdit(row: DeptTreeNode) {
  editingId.value = row.id
  Object.assign(form, {
    parentId: row.parentId ?? 0,
    name: row.name,
    orderNo: row.orderNo ?? 0,
    status: row.status || 'ACTIVE'
  })
  dialogVisible.value = true
  await nextTick()
  formRef.value?.clearValidate()
}

/** 处理表格行内「更多」菜单操作 */
function handleRowCommand(cmd: string, row: DeptTreeNode) {
  if (cmd === 'addChild') {
    openCreate(row.id)
  } else if (cmd === 'delete') {
    confirmDelete(row)
  }
}

/** 校验并保存部门信息 */
async function saveDept() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return

  saving.value = true
  try {
    const payload = {
      parentId: form.parentId ?? 0,
      name: form.name.trim(),
      orderNo: form.orderNo ?? 0,
      status: form.status
    }
    if (editingId.value) {
      await systemApi.updateDept(editingId.value, payload)
    } else {
      await systemApi.createDept(payload)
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

/** 弹出二次确认后删除指定部门 */
async function confirmDelete(row: DeptTreeNode) {
  try {
    await ElMessageBox.confirm(`确定要删除部门「${row.name}」吗？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '确定删除',
      cancelButtonText: '取消'
    })
  } catch {
    return
  }
  try {
    await systemApi.deleteDept(row.id)
    uiNotify.success('已删除')
    await loadData()
  } catch {
    return
  }
}

onMounted(async () => {
  statusDict.value = await systemApi.listDictItems('sys_common_status').catch(() => [])
  await loadData()
})
</script>
