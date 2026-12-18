<template>
  <div class="page-card">
    <div class="section-title">
      <el-icon><List /></el-icon>
      <span>数据列表</span>
    </div>
    <div class="toolbar-bar">
      <el-button v-perm="'system:role:create'" size="small" type="primary" icon="Plus" @click="openCreate">
        新增角色
      </el-button>
    </div>

    <el-table :data="roles" v-loading="loading" border stripe>
      <el-table-column prop="id" label="ID" width="70" align="center" />
      <el-table-column prop="code" label="角色编码" width="160" align="left" />
      <el-table-column prop="name" label="角色名称" width="150" align="left" />
      <el-table-column prop="dataScope" label="数据权限范围" width="170" align="center" />
      <el-table-column prop="remark" label="备注" min-width="200" align="left" />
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

    <el-dialog
      v-model="dialogVisible"
      :title="editingId ? '编辑角色与权限' : '新增角色'"
      width="680px"
      :close-on-press-escape="true"
    >
      <el-form :model="form" label-width="96px" label-position="left" require-asterisk-position="right">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="角色编码" required>
              <el-input
                v-model="form.code"
                :readonly="Boolean(editingId)"
                placeholder="请输入角色编码（如 DEPT_MANAGER）"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="角色名称" required>
              <el-input v-model="form.name" placeholder="请输入角色名称" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="数据范围" required>
              <el-select v-model="form.dataScope" placeholder="请选择数据权限范围" style="width: 100%">
                <el-option label="全部数据 (ALL)" value="ALL" />
                <el-option label="本部门及下级 (DEPT_AND_CHILD)" value="DEPT_AND_CHILD" />
                <el-option label="仅本部门 (DEPT)" value="DEPT" />
                <el-option label="仅本人 (SELF)" value="SELF" />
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
import { nextTick, onMounted, reactive, ref } from 'vue'
import type { ElTree } from 'element-plus'
import { systemApi, type MenuTreeNode, type SysRole } from '../../api/system'
import { ACTION_COL_WIDTH_DOUBLE } from '../../constants/ui'
import { uiNotify } from '../../utils/notify'

const loading = ref(false)
const saving = ref(false)
const roles = ref<SysRole[]>([])
const menuTree = ref<MenuTreeNode[]>([])
const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const treeRef = ref<InstanceType<typeof ElTree>>()

const form = reactive({
  code: '',
  name: '',
  dataScope: 'SELF',
  remark: ''
})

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
  treeRef.value?.setCheckedKeys(row.menuIds || [])
}

/** 保存角色基础信息及勾选的菜单权限集合 */
async function saveRole() {
  saving.value = true
  try {
    const checked = (treeRef.value?.getCheckedKeys(false) as number[]) || []
    const half = (treeRef.value?.getHalfCheckedKeys() as number[]) || []
    const menuIds = Array.from(new Set([...checked, ...half]))

    if (editingId.value) {
      await systemApi.updateRole(editingId.value, { ...form, menuIds })
    } else {
      await systemApi.createRole({ ...form, menuIds })
    }
    uiNotify.success('保存成功')
    dialogVisible.value = false
    await loadData()
  } finally {
    saving.value = false
  }
}

/** 删除指定角色 */
async function handleDelete(id: number) {
  await systemApi.deleteRole(id)
  uiNotify.success('已删除')
  await loadData()
}

onMounted(loadData)
</script>
