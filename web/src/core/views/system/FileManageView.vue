<template>
  <div class="page-card">
    <div class="section-title">
      <el-icon><Search /></el-icon>
      <span>查询条件</span>
    </div>
    <el-form :inline="true" :model="query" class="filter-bar">
      <el-form-item label="文件关键字">
        <el-input
          v-model="query.keyword"
          placeholder="请输入文件名或上传人"
          clearable
          style="width: 220px"
          @keyup.enter="handleSearch"
        />
      </el-form-item>
      <el-form-item label="业务分类">
        <el-input
          v-model="query.bizType"
          placeholder="如 general / order"
          clearable
          style="width: 160px"
          @keyup.enter="handleSearch"
        />
      </el-form-item>
      <el-form-item label="扩展名">
        <el-select v-model="query.ext" placeholder="请选择扩展名" clearable style="width: 140px">
          <el-option v-for="e in extOptions" :key="e" :label="e.toUpperCase()" :value="e" />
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
      <el-button v-perm="'system:file:upload'" size="small" type="primary" icon="Upload" @click="openUpload">
        上传文件
      </el-button>
    </div>

    <el-table :data="rows" v-loading="loading" row-key="id" border stripe>
      <el-table-column prop="id" label="ID" width="70" align="center" />
      <el-table-column prop="originalName" label="文件名" min-width="220" align="left" show-overflow-tooltip />
      <el-table-column label="业务分类" width="120" align="center">
        <template #default="{ row }">{{ row.bizType || '-' }}</template>
      </el-table-column>
      <el-table-column label="类型" width="90" align="center">
        <template #default="{ row }">
          <el-tag size="small" effect="plain">{{ row.ext.toUpperCase() }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="文件大小" width="110" align="right">
        <template #default="{ row }">{{ formatFileSize(row.sizeBytes) }}</template>
      </el-table-column>
      <el-table-column label="上传人" width="110" align="left">
        <template #default="{ row }">{{ row.uploaderName || '-' }}</template>
      </el-table-column>
      <el-table-column prop="createdAt" label="上传时间" :width="DATETIME_COL_WIDTH" align="center" />
      <el-table-column label="操作" :width="ACTION_COL_WIDTH_DOUBLE" align="center" fixed="right">
        <template #default="{ row }">
          <el-button
            size="small"
            link
            type="primary"
            icon="Download"
            :loading="downloadingId === row.id"
            @click="handleDownload(row)"
          >
            下载
          </el-button>
          <el-popconfirm title="确定删除该文件？" @confirm="handleDelete(row.id)">
            <template #reference>
              <el-button v-perm="'system:file:delete'" size="small" link type="danger" icon="Delete">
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
        :total="total"
        :layout="PAGINATION_LAYOUT"
        @size-change="handleSearch"
        @current-change="loadData"
      />
    </div>

    <el-dialog v-model="uploadVisible" title="上传文件" width="520px" :close-on-press-escape="true">
      <el-form :model="uploadForm" label-width="88px" label-position="left" require-asterisk-position="right">
        <el-form-item label="业务分类">
          <el-input v-model="uploadForm.bizType" placeholder="默认 general，如 order / contract" />
        </el-form-item>
        <el-form-item label="关联ID">
          <el-input v-model="uploadForm.bizId" placeholder="可选，关联业务单据 ID" />
        </el-form-item>
        <el-form-item label="选择文件">
          <VbFileUpload
            :biz-type="uploadForm.bizType || 'general'"
            :biz-id="uploadForm.bizId || undefined"
            @uploaded="handleUploaded"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="uploadVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
/**
 * 系统统一文件管理页面：支持文件条件检索、安全上传（含扩展名与魔数校验）、流式下载与逻辑删除。
 */
import { onMounted, reactive, ref } from 'vue'
import { fileApi, type SysFileVO } from '../../api/file'
import VbFileUpload from '../../components/VbFileUpload.vue'
import {
  ACTION_COL_WIDTH_DOUBLE,
  DATETIME_COL_WIDTH,
  DEFAULT_PAGE,
  DEFAULT_PAGE_SIZE,
  PAGE_SIZE_OPTIONS,
  PAGINATION_LAYOUT
} from '../../constants/ui'
import { uiNotify } from '../../utils/notify'

const extOptions = ['png', 'jpg', 'jpeg', 'gif', 'webp', 'pdf', 'doc', 'docx', 'xls', 'xlsx', 'csv', 'txt', 'zip']

const loading = ref(false)
const downloadingId = ref<number | null>(null)
const uploadVisible = ref(false)
const rows = ref<SysFileVO[]>([])
const total = ref(0)

const query = reactive({
  page: DEFAULT_PAGE,
  size: DEFAULT_PAGE_SIZE,
  keyword: '',
  bizType: '',
  ext: ''
})

const uploadForm = reactive({
  bizType: 'general',
  bizId: ''
})

/** 将字节大小格式化为易读单位 */
function formatFileSize(bytes?: number): string {
  if (bytes === undefined || bytes === null || Number.isNaN(bytes)) return '-'
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / 1024 / 1024).toFixed(2)} MB`
}

/** 分页查询文件列表 */
async function loadData() {
  loading.value = true
  try {
    const res = await fileApi.list({
      page: query.page,
      size: query.size,
      keyword: query.keyword.trim() || undefined,
      bizType: query.bizType.trim() || undefined,
      ext: query.ext || undefined
    })
    rows.value = res.records
    total.value = res.total
  } finally {
    loading.value = false
  }
}

/** 触发检索并回到第一页 */
function handleSearch() {
  query.page = DEFAULT_PAGE
  loadData()
}

/** 重置筛选条件 */
function handleReset() {
  query.keyword = ''
  query.bizType = ''
  query.ext = ''
  handleSearch()
}

/** 打开上传文件弹窗 */
function openUpload() {
  uploadForm.bizType = 'general'
  uploadForm.bizId = ''
  uploadVisible.value = true
}

/** 上传成功后关闭弹窗并刷新列表 */
async function handleUploaded() {
  uploadVisible.value = false
  query.page = DEFAULT_PAGE
  await loadData()
}

/** 安全下载指定文件 */
async function handleDownload(row: SysFileVO) {
  downloadingId.value = row.id
  try {
    await fileApi.download(row.id, row.originalName)
  } finally {
    downloadingId.value = null
  }
}

/** 逻辑删除指定文件 */
async function handleDelete(id: number) {
  try {
    await fileApi.remove(id)
    uiNotify.success('文件已删除')
    await loadData()
  } catch {
    return
  }
}

onMounted(loadData)
</script>
