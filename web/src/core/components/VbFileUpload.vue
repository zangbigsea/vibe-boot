<template>
  <div class="vb-file-upload">
    <el-upload
      :show-file-list="false"
      :accept="acceptAttr"
      :http-request="handleCustomUpload"
      :before-upload="beforeUpload"
      :disabled="uploading || disabled"
    >
      <el-button type="primary" :loading="uploading" :disabled="disabled" icon="Upload">
        {{ buttonText }}
      </el-button>
      <template #tip>
        <div class="upload-tip">
          支持 {{ allowedExtensions.join(' / ') }} 格式，单文件不超过 {{ maxSizeMb }}MB
        </div>
      </template>
    </el-upload>
  </div>
</template>

<script setup lang="ts">
/**
 * 通用可复用安全文件上传组件：
 * 内置扩展名白名单与大小上限前置校验、上传防连点 loading 与业务分类绑定，
 * 供系统文件管理及任意扩展业务模块直接复用。
 */
import { computed, ref } from 'vue'
import type { UploadRawFile, UploadRequestOptions } from 'element-plus'
import { fileApi, type SysFileVO } from '../api/file'
import { uiNotify } from '../utils/notify'

const props = withDefaults(
  defineProps<{
    /** 业务归属分类编码（默认 general） */
    bizType?: string
    /** 关联业务记录 ID（可选） */
    bizId?: string
    /** 按钮展示文案 */
    buttonText?: string
    /** 单文件大小上限（MB，默认 10） */
    maxSizeMb?: number
    /** 允许的文件扩展名列表 */
    allowedExtensions?: string[]
    /** 是否禁用 */
    disabled?: boolean
  }>(),
  {
    bizType: 'general',
    buttonText: '选择并上传文件',
    maxSizeMb: 10,
    allowedExtensions: () => [
      'png', 'jpg', 'jpeg', 'gif', 'webp',
      'pdf', 'doc', 'docx', 'xls', 'xlsx', 'csv', 'txt', 'zip'
    ],
    disabled: false
  }
)

const emit = defineEmits<{
  /** 上传成功后回调返回文件元数据 */
  (e: 'uploaded', file: SysFileVO): void
}>()

const uploading = ref(false)

const acceptAttr = computed(() => props.allowedExtensions.map((ext) => `.${ext}`).join(','))

/** 上传前校验扩展名白名单与文件大小 */
function beforeUpload(rawFile: UploadRawFile): boolean {
  const dot = rawFile.name.lastIndexOf('.')
  const ext = dot > 0 ? rawFile.name.slice(dot + 1).toLowerCase() : ''
  if (!ext || !props.allowedExtensions.map((e) => e.toLowerCase()).includes(ext)) {
    uiNotify.warn(`不支持的文件类型：${ext || '未知'}`)
    return false
  }
  if (rawFile.size > props.maxSizeMb * 1024 * 1024) {
    uiNotify.warn(`文件大小不能超过 ${props.maxSizeMb}MB`)
    return false
  }
  return true
}

/** 委托统一安全文件 API 完成上传 */
async function handleCustomUpload(options: UploadRequestOptions) {
  uploading.value = true
  try {
    const vo = await fileApi.upload(options.file, props.bizType, props.bizId)
    uiNotify.success(`上传成功：${vo.originalName}`)
    emit('uploaded', vo)
  } catch {
    return
  } finally {
    uploading.value = false
  }
}
</script>

<style scoped>
.vb-file-upload {
  display: inline-block;
}

.upload-tip {
  margin-top: 6px;
  font-size: 12px;
  color: #64748b;
}
</style>
