/**
 * 统一安全文件管理前端 API 模块（上传、分页查询、流式下载与逻辑删除）。
 */
import axios from 'axios'
import { ElMessage } from 'element-plus'
import { getToken, http, type PageResult } from './http'

/** 文件元数据信息 */
export interface SysFileVO {
  /** 文件主键 ID */
  id: number
  /** 原始清洗后文件名 */
  originalName: string
  /** 小写扩展名（不含点号） */
  ext: string
  /** MIME 类型 */
  contentType: string
  /** 文件字节大小 */
  sizeBytes: number
  /** SHA-256 摘要 */
  sha256: string
  /** 业务分类编码 */
  bizType?: string
  /** 关联业务记录 ID */
  bizId?: string
  /** 存储引擎类型 */
  storageType: string
  /** 上传人 ID */
  uploaderId?: number
  /** 上传人名称 */
  uploaderName?: string
  /** 上传时间 (yyyy-MM-dd HH:mm:ss) */
  createdAt: string
}

/** 文件分页查询参数 */
export interface FileQuery {
  page: number
  size: number
  keyword?: string
  bizType?: string
  ext?: string
}

/** 从响应头解析下载文件名 */
function resolveDownloadName(header: string | undefined, fallback: string): string {
  if (!header) return fallback
  const utfMatch = header.match(/filename\*=UTF-8''([^;]+)/i)
  if (utfMatch?.[1]) {
    try {
      return decodeURIComponent(utfMatch[1])
    } catch {
      return fallback
    }
  }
  const normalMatch = header.match(/filename="?([^";]+)"?/i)
  return normalMatch?.[1] || fallback
}

/** 触发浏览器 Blob 下载 */
export function triggerBlobDownload(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  URL.revokeObjectURL(url)
}

/** 带鉴权下载二进制流文件 */
export async function downloadWithAuth(
  url: string,
  fallbackName: string,
  params?: Record<string, unknown>
) {
  const token = getToken()
  try {
    const resp = await axios.get(url, {
      params,
      responseType: 'blob',
      headers: token ? { Authorization: `Bearer ${token}` } : {}
    })
    const filename = resolveDownloadName(resp.headers['content-disposition'], fallbackName)
    triggerBlobDownload(resp.data as Blob, filename)
  } catch (err: any) {
    ElMessage.error(err?.message || '文件下载失败')
    throw err
  }
}

/** 统一安全文件 API 集合 */
export const fileApi = {
  /** 分页查询文件列表 */
  list(params: FileQuery) {
    return http.get<never, PageResult<SysFileVO>>('/api/system/files', { params })
  },
  /** 安全上传单个文件 */
  upload(file: File, bizType = 'general', bizId?: string) {
    const formData = new FormData()
    formData.append('file', file)
    return http.post<never, SysFileVO>('/api/system/files/upload', formData, {
      params: { bizType, bizId: bizId || undefined },
      headers: { 'Content-Type': 'multipart/form-data' }
    })
  },
  /** 流式下载指定文件 */
  download(id: number, fallbackName: string) {
    return downloadWithAuth(`/api/system/files/${id}/download`, fallbackName)
  },
  /** 删除指定文件 */
  remove(id: number) {
    return http.delete<never, void>(`/api/system/files/${id}`)
  }
}
