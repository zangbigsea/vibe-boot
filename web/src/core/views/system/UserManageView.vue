<template>
  <div class="page-card">
    <div class="section-title">
      <el-icon><Search /></el-icon>
      <span>查询条件</span>
    </div>
    <el-form :inline="true" :model="query" class="filter-bar">
      <el-form-item label="用户关键字">
        <el-input
          v-model="query.keyword"
          placeholder="请输入用户名或昵称"
          clearable
          style="width: 220px"
          @keyup.enter="handleSearch"
        />
      </el-form-item>
      <el-form-item label="账号状态">
        <el-select v-model="query.status" placeholder="请选择账号状态" clearable style="width: 150px">
          <el-option label="启用" value="ACTIVE" />
          <el-option label="停用" value="DISABLED" />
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
      <el-button v-perm="'system:user:create'" size="small" type="primary" icon="Plus" @click="openCreate">
        新增用户
      </el-button>
    </div>

    <el-table :data="rows" v-loading="loading" row-key="id" border stripe>
      <el-table-column prop="id" label="ID" width="70" align="center" />
      <el-table-column prop="username" label="用户名" width="130" align="left" />
      <el-table-column prop="nickname" label="昵称" width="140" align="left" />
      <el-table-column label="所属部门" width="140" align="left">
        <template #default="{ row }">
          {{ deptNameMap[row.deptId] || row.deptId }}
        </template>
      </el-table-column>
      <el-table-column label="角色" min-width="160" align="left">
        <template #default="{ row }">
          <div v-if="row.roleNames?.length" class="role-tag-list">
            <el-tag v-for="r in row.roleNames" :key="r" size="small" disable-transitions>
              {{ r }}
            </el-tag>
          </div>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="130" align="center">
        <template #default="{ row }">
          <span class="status-dot-wrap">
            <span
              class="status-dot"
              :class="row.status === 'ACTIVE' ? 'status-dot--active' : 'status-dot--inactive'"
            />
            <span>{{ row.status === 'ACTIVE' ? '启用' : '停用' }}</span>
          </span>
          <el-tooltip
            v-if="row.locked"
            :content="`登录失败锁定中，剩余约 ${Math.max(1, Math.ceil((row.lockRemainingSeconds || 0) / 60))} 分钟`"
            placement="top"
          >
            <el-tag size="small" type="danger" effect="light" style="margin-left: 6px">已锁定</el-tag>
          </el-tooltip>
        </template>
      </el-table-column>
      <el-table-column prop="createdAt" label="创建时间" :width="DATETIME_COL_WIDTH" align="center" />
      <el-table-column label="操作" :width="ACTION_COL_WIDTH_DOUBLE" align="center" fixed="right">
        <template #default="{ row }">
          <el-button v-perm="'system:user:update'" size="small" link type="primary" icon="Edit" @click="openEdit(row)">
            编辑
          </el-button>
          <el-dropdown trigger="click" @command="(cmd: string) => handleRowCommand(cmd, row)">
            <el-button size="small" link type="primary">
              更多<el-icon class="el-icon--right"><ArrowDown /></el-icon>
            </el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="resetPwd" :disabled="!authStore.hasPerm('system:user:update')">
                  重置密码
                </el-dropdown-item>
                <el-dropdown-item
                  v-if="row.locked"
                  command="unlock"
                  :disabled="!authStore.hasPerm('system:user:update')"
                >
                  解除锁定
                </el-dropdown-item>
                <el-dropdown-item
                  v-if="row.username !== 'admin'"
                  command="delete"
                  divided
                  :disabled="!authStore.hasPerm('system:user:delete')"
                >
                  <span style="color: #ef4444">删除</span>
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </template>
      </el-table-column>
    </el-table>

    <div class="pagination-bar">
      <el-pagination
        v-model:current-page="query.page"
        v-model:page-size="query.size"
        :page-sizes="PAGE_SIZE_OPTIONS"
        :total="total"
        :layout="PAGINATION_LAYOUT"
        @size-change="handleSearch"
        @current-change="loadData"
      />
    </div>

    <el-dialog
      v-model="dialogVisible"
      :title="editingId ? '编辑用户' : '新增用户'"
      width="680px"
      :close-on-press-escape="true"
    >
      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-width="88px"
        label-position="left"
        require-asterisk-position="right"
      >
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="用户名" prop="username">
              <el-input
                v-model="form.username"
                :readonly="Boolean(editingId)"
                placeholder="请输入登录用户名"
              />
            </el-form-item>
          </el-col>
          <el-col v-if="!editingId" :span="12">
            <el-form-item label="初始密码" prop="password" required>
              <el-input v-model="form.password" type="password" show-password placeholder="请输入初始密码（至少6位）" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="昵称" prop="nickname">
              <el-input v-model="form.nickname" placeholder="请输入用户昵称" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="所属部门" prop="deptId">
              <el-select v-model="form.deptId" placeholder="请选择所属部门" style="width: 100%">
                <el-option v-for="d in depts" :key="d.id" :label="d.name" :value="d.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="分配角色">
              <el-select v-model="form.roleIds" multiple placeholder="请选择分配角色" style="width: 100%">
                <el-option v-for="r in roles" :key="r.id" :label="r.name" :value="r.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="状态">
              <el-radio-group v-model="form.status">
                <el-radio value="ACTIVE">启用</el-radio>
                <el-radio value="DISABLED">停用</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">关闭</el-button>
        <el-button type="primary" :loading="saving" @click="saveUser">保存</el-button>
      </template>
    </el-dialog>

    <!-- 管理员重置用户密码弹窗 -->
    <el-dialog v-model="resetPwdVisible" title="重置用户密码" width="460px" :close-on-press-escape="true">
      <el-form
        ref="resetPwdFormRef"
        :model="resetPwdForm"
        :rules="resetPwdRules"
        label-width="84px"
        label-position="left"
        require-asterisk-position="right"
      >
        <el-form-item label="目标账号">
          <el-input :model-value="resetTargetLabel" readonly />
        </el-form-item>
        <el-form-item label="新密码" prop="newPassword">
          <el-input
            v-model="resetPwdForm.newPassword"
            type="password"
            show-password
            placeholder="请输入新密码（6-64位）"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="resetPwdVisible = false">关闭</el-button>
        <el-button type="primary" :loading="resettingPwd" @click="confirmResetPassword">确定重置</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
/**
 * 系统用户管理页面：支持用户分页检索（默认 10 条/页）、新增、编辑、部门及角色分配与逻辑删除。
 */
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { systemApi, type SysDept, type SysRole, type SysUser } from '../../api/system'
import {
  ACTION_COL_WIDTH_DOUBLE,
  DATETIME_COL_WIDTH,
  DEFAULT_PAGE,
  DEFAULT_PAGE_SIZE,
  PAGE_SIZE_OPTIONS,
  PAGINATION_LAYOUT
} from '../../constants/ui'
import { useAuthStore } from '../../stores/auth'
import { uiNotify } from '../../utils/notify'

const authStore = useAuthStore()
const loading = ref(false)
const saving = ref(false)
const resettingPwd = ref(false)
const resetPwdVisible = ref(false)
const resetTargetId = ref<number | null>(null)
const resetTargetLabel = ref('')
const resetPwdFormRef = ref<FormInstance>()
const resetPwdForm = reactive({ newPassword: '' })
const resetPwdRules: FormRules = {
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 64, message: '新密码长度须为 6-64 位', trigger: 'blur' }
  ]
}
const rows = ref<SysUser[]>([])
const total = ref(0)
const depts = ref<SysDept[]>([])
const roles = ref<SysRole[]>([])

const query = reactive({ page: DEFAULT_PAGE, size: DEFAULT_PAGE_SIZE, keyword: '', status: '' })
const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const formRef = ref<FormInstance>()
const form = reactive({
  username: '',
  password: '',
  nickname: '',
  deptId: 1,
  roleIds: [] as number[],
  status: 'ACTIVE'
})

const rules: FormRules = {
  username: [{ required: true, whitespace: true, message: '请输入用户名', trigger: 'blur' }],
  password: [
    {
      validator: (_rule, value: string, callback) => {
        if (!editingId.value) {
          if (!value || !value.trim()) {
            callback(new Error('请输入初始密码'))
            return
          }
          if (value.length < 6) {
            callback(new Error('初始密码至少 6 位'))
            return
          }
        }
        callback()
      },
      trigger: 'blur'
    }
  ],
  nickname: [{ required: true, whitespace: true, message: '请输入昵称', trigger: 'blur' }],
  deptId: [{ required: true, message: '请选择所属部门', trigger: 'change' }]
}

/** 部门 ID 到部门名称的映射表，用于列表回显 */
const deptNameMap = computed(() => {
  const map: Record<number, string> = {}
  depts.value.forEach((d) => {
    map[d.id] = d.name
  })
  return map
})

/** 分页加载用户列表 */
async function loadData() {
  loading.value = true
  try {
    const res = await systemApi.listUsers({
      page: query.page,
      size: query.size,
      keyword: query.keyword || undefined,
      status: query.status || undefined
    })
    rows.value = res.records
    total.value = res.total
  } finally {
    loading.value = false
  }
}

/** 执行查询并回到第一页 */
function handleSearch() {
  query.page = DEFAULT_PAGE
  loadData()
}

/** 重置筛选条件并重新加载 */
function handleReset() {
  query.keyword = ''
  query.status = ''
  handleSearch()
}

/** 加载部门与角色下拉选项元数据 */
async function loadMeta() {
  const [deptList, roleList] = await Promise.all([systemApi.listDepts(), systemApi.listRoles()])
  depts.value = deptList
  roles.value = roleList
}

/** 打开新增用户弹窗 */
async function openCreate() {
  editingId.value = null
  Object.assign(form, {
    username: '',
    password: '',
    nickname: '',
    deptId: depts.value[0]?.id || 1,
    roleIds: [],
    status: 'ACTIVE'
  })
  dialogVisible.value = true
  await nextTick()
  formRef.value?.clearValidate()
}

/** 打开编辑用户弹窗并回填原数据 */
async function openEdit(row: SysUser) {
  editingId.value = row.id
  Object.assign(form, {
    username: row.username,
    password: '',
    nickname: row.nickname,
    deptId: row.deptId,
    roleIds: [...row.roleIds],
    status: row.status
  })
  dialogVisible.value = true
  await nextTick()
  formRef.value?.clearValidate()
}

/** 提交新增或更新用户表单（保持当前分页页码） */
async function saveUser() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return

  saving.value = true
  try {
    if (editingId.value) {
      await systemApi.updateUser(editingId.value, {
        nickname: form.nickname.trim(),
        deptId: form.deptId,
        roleIds: form.roleIds,
        status: form.status
      })
    } else {
      await systemApi.createUser({
        ...form,
        username: form.username.trim(),
        nickname: form.nickname.trim()
      })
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

/** 处理表格行内「更多」菜单操作 */
async function handleRowCommand(cmd: string, row: SysUser) {
  if (cmd === 'resetPwd') {
    resetTargetId.value = row.id
    resetTargetLabel.value = `${row.username}（${row.nickname}）`
    resetPwdForm.newPassword = ''
    resetPwdVisible.value = true
    await nextTick()
    resetPwdFormRef.value?.clearValidate()
    return
  }
  if (cmd === 'unlock') {
    try {
      await ElMessageBox.confirm(`确定解除账号「${row.username}」的登录锁定？`, '解锁确认', {
        type: 'warning',
        confirmButtonText: '确定解锁',
        cancelButtonText: '取消'
      })
    } catch {
      return
    }
    try {
      await systemApi.unlockUser(row.id)
      uiNotify.success('账号已解除锁定')
      await loadData()
    } catch {
      return
    }
    return
  }
  if (cmd === 'delete') {
    try {
      await ElMessageBox.confirm(`确定删除用户「${row.username}」？`, '删除确认', {
        type: 'warning',
        confirmButtonText: '确定删除',
        cancelButtonText: '取消'
      })
    } catch {
      return
    }
    await handleDelete(row.id)
  }
}

/** 确认重置指定用户密码 */
async function confirmResetPassword() {
  const valid = await resetPwdFormRef.value?.validate().catch(() => false)
  if (!valid || !resetTargetId.value) return
  resettingPwd.value = true
  try {
    await systemApi.resetUserPassword(resetTargetId.value, resetPwdForm.newPassword)
    uiNotify.success('密码重置成功')
    resetPwdVisible.value = false
  } catch {
    return
  } finally {
    resettingPwd.value = false
  }
}

/** 删除指定用户 */
async function handleDelete(id: number) {
  try {
    await systemApi.deleteUser(id)
    uiNotify.success('已删除')
    await loadData()
  } catch {
    return
  }
}

onMounted(async () => {
  await loadMeta()
  await loadData()
})
</script>

<style scoped>
.role-tag-list {
  display: inline-flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}
</style>
