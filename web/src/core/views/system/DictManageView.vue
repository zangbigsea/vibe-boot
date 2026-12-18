<template>
  <el-row :gutter="16">
    <el-col :xs="24" :md="9">
      <div class="page-card">
        <div class="section-title">
          <el-icon><List /></el-icon>
          <span>字典类型列表</span>
        </div>
        <div class="toolbar-bar">
          <el-button v-perm="'system:dict:create'" size="small" type="primary" icon="Plus" @click="typeDialog = true">
            新增类型
          </el-button>
        </div>
        <el-table
          :data="dictTypes"
          highlight-current-row
          border
          @current-change="selectType"
        >
          <el-table-column prop="code" label="编码" min-width="120" align="left" />
          <el-table-column prop="name" label="名称" min-width="110" align="left" />
        </el-table>
      </div>
    </el-col>

    <el-col :xs="24" :md="15">
      <div class="page-card">
        <div class="section-title">
          <el-icon><List /></el-icon>
          <span>数据列表 {{ selectedCode ? `(${selectedCode})` : '' }}</span>
        </div>
        <div class="toolbar-bar">
          <el-button
            v-if="selectedCode"
            v-perm="'system:dict:create'"
            size="small"
            type="primary"
            icon="Plus"
            @click="openCreateItem"
          >
            新增字典项
          </el-button>
        </div>

        <el-table :data="dictItems" v-loading="loadingItems" border stripe>
          <el-table-column prop="label" label="显示标签" width="120" align="left" />
          <el-table-column prop="itemValue" label="字典值" width="130" align="left" />
          <el-table-column label="样式" width="100" align="center">
            <template #default="{ row }">
              <el-tag :type="tagType(row.tagType)" size="small">{{ row.label }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="orderNo" label="排序" width="75" align="right" />
          <el-table-column label="操作" :width="ACTION_COL_WIDTH_DOUBLE" align="center" fixed="right">
            <template #default="{ row }">
              <el-button v-perm="'system:dict:update'" size="small" link type="primary" icon="Edit" @click="openEditItem(row)">
                编辑
              </el-button>
              <el-popconfirm title="确定删除该字典项？" @confirm="deleteItem(row.id)">
                <template #reference>
                  <el-button v-perm="'system:dict:delete'" size="small" link type="danger" icon="Delete">
                    删除
                  </el-button>
                </template>
              </el-popconfirm>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </el-col>

    <el-dialog v-model="typeDialog" title="新增字典类型" width="520px" :close-on-press-escape="true">
      <el-form :model="typeForm" label-width="84px" label-position="left" require-asterisk-position="right">
        <el-form-item label="编码" required>
          <el-input v-model="typeForm.code" placeholder="请输入字典类型编码（如 biz_priority）" />
        </el-form-item>
        <el-form-item label="名称" required>
          <el-input v-model="typeForm.name" placeholder="请输入字典类型名称" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="typeForm.remark" placeholder="请输入备注说明" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="typeDialog = false">关闭</el-button>
        <el-button type="primary" @click="saveType">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="itemDialog"
      :title="editingItemId ? '编辑字典项' : '新增字典项'"
      width="520px"
      :close-on-press-escape="true"
    >
      <el-form :model="itemForm" label-width="84px" label-position="left" require-asterisk-position="right">
        <el-form-item label="标签名" required>
          <el-input v-model="itemForm.label" placeholder="请输入显示标签" />
        </el-form-item>
        <el-form-item label="字典值" required>
          <el-input v-model="itemForm.itemValue" placeholder="请输入字典存储值" />
        </el-form-item>
        <el-form-item label="Tag 颜色">
          <el-select v-model="itemForm.tagType" placeholder="请选择 Tag 样式" clearable style="width: 100%">
            <el-option label="primary" value="primary" />
            <el-option label="success" value="success" />
            <el-option label="warning" value="warning" />
            <el-option label="danger" value="danger" />
            <el-option label="info" value="info" />
          </el-select>
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="itemForm.orderNo" :min="0" placeholder="请输入排序号" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="itemDialog = false">关闭</el-button>
        <el-button type="primary" @click="saveItem">保存</el-button>
      </template>
    </el-dialog>
  </el-row>
</template>

<script setup lang="ts">
/**
 * 系统数据字典管理页面：左侧维护字典类型，右侧联动维护字典明细项及样式标签。
 */
import { onMounted, reactive, ref } from 'vue'
import { systemApi, type SysDictData, type SysDictType } from '../../api/system'
import { ACTION_COL_WIDTH_DOUBLE } from '../../constants/ui'
import { uiNotify } from '../../utils/notify'

const dictTypes = ref<SysDictType[]>([])
const dictItems = ref<SysDictData[]>([])
const selectedCode = ref('')
const loadingItems = ref(false)

const typeDialog = ref(false)
const typeForm = reactive({ code: '', name: '', remark: '' })

const itemDialog = ref(false)
const editingItemId = ref<number | null>(null)
const itemForm = reactive({ label: '', itemValue: '', tagType: 'primary', orderNo: 1 })

type TagType = 'primary' | 'success' | 'warning' | 'danger' | 'info'

/** 规范化 Element Plus Tag 类型 */
function tagType(v?: string): TagType {
  if (v === 'success' || v === 'warning' || v === 'danger' || v === 'info' || v === 'primary') {
    return v
  }
  return 'info'
}

/** 加载字典类型列表并默认选中第一项 */
async function loadTypes() {
  dictTypes.value = await systemApi.listDictTypes()
  if (dictTypes.value.length && !selectedCode.value) {
    await selectType(dictTypes.value[0])
  }
}

/** 选中字典类型并加载右侧字典明细 */
async function selectType(row: SysDictType | null) {
  if (!row) return
  selectedCode.value = row.code
  loadingItems.value = true
  try {
    dictItems.value = await systemApi.listDictItems(row.code)
  } finally {
    loadingItems.value = false
  }
}

/** 保存新增字典类型 */
async function saveType() {
  await systemApi.createDictType({ ...typeForm })
  uiNotify.success('字典类型已创建')
  typeDialog.value = false
  Object.assign(typeForm, { code: '', name: '', remark: '' })
  await loadTypes()
}

/** 打开新增字典项弹窗 */
function openCreateItem() {
  editingItemId.value = null
  Object.assign(itemForm, { label: '', itemValue: '', tagType: 'primary', orderNo: dictItems.value.length + 1 })
  itemDialog.value = true
}

/** 打开编辑字典项弹窗 */
function openEditItem(row: SysDictData) {
  editingItemId.value = row.id
  Object.assign(itemForm, {
    label: row.label,
    itemValue: row.itemValue,
    tagType: row.tagType || 'primary',
    orderNo: row.orderNo
  })
  itemDialog.value = true
}

/** 保存新增或修改的字典明细项 */
async function saveItem() {
  if (editingItemId.value) {
    await systemApi.updateDictItem(editingItemId.value, { ...itemForm })
  } else {
    await systemApi.createDictItem(selectedCode.value, { ...itemForm })
  }
  uiNotify.success('保存成功')
  itemDialog.value = false
  dictItems.value = await systemApi.listDictItems(selectedCode.value)
}

/** 删除指定字典明细项 */
async function deleteItem(id: number) {
  await systemApi.deleteDictItem(id)
  uiNotify.success('已删除')
  dictItems.value = await systemApi.listDictItems(selectedCode.value)
}

onMounted(loadTypes)
</script>
