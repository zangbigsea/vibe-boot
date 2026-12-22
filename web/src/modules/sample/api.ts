/**
 * 示例订单业务模块前端 API 封装。
 */
import { downloadWithAuth } from '@/core/api/file'
import { http, type PageResult } from '@/core/api/http'

/** 示例销售订单记录类型 */
export interface SampleOrder {
  /** 主键 ID */
  id: number
  /** 订单编号 */
  orderNo: string
  /** 客户名称 */
  customerName: string
  /** 所属大区字典值 */
  region: string
  /** 订单金额（元） */
  amount: number
  /** 订单状态字典值 */
  status: string
  /** 下单日期 (YYYY-MM-DD) */
  orderDate: string
  /** 备注 */
  remark?: string
  /** 归属部门 ID */
  deptId?: number
  /** 负责人用户 ID */
  ownerId?: number
}

/** 示例订单分页筛选查询参数 */
export interface SampleOrderQuery {
  page: number
  size: number
  keyword?: string
  status?: string
  region?: string
}

/** 通用 Excel 批量导入结果 */
export interface ExcelImportResult {
  totalRows: number
  successCount: number
  failureCount: number
  errors: Array<{ rowNum: number; message: string }>
}

/** 示例订单接口集合 */
export const sampleOrderApi = {
  /** 分页查询订单列表 */
  list(params: SampleOrderQuery) {
    return http.get<never, PageResult<SampleOrder>>('/api/sample/orders', { params })
  },
  /** 新增订单 */
  create(data: Omit<SampleOrder, 'id'>) {
    return http.post<never, SampleOrder>('/api/sample/orders', data)
  },
  /** 修改订单 */
  update(id: number, data: Omit<SampleOrder, 'id'>) {
    return http.put<never, SampleOrder>(`/api/sample/orders/${id}`, data)
  },
  /** 逻辑删除订单 */
  remove(id: number) {
    return http.delete<never, void>(`/api/sample/orders/${id}`)
  },
  /** 下载示例订单 Excel 导入模板 */
  downloadTemplate() {
    return downloadWithAuth('/api/sample/orders/import-template', '示例订单导入模板.xlsx')
  },
  /** 批量导入示例订单 Excel */
  importExcel(file: File) {
    const formData = new FormData()
    formData.append('file', file)
    return http.post<never, ExcelImportResult>('/api/sample/orders/import', formData, {
      headers: { 'Content-Type': 'multipart/form-data' }
    })
  },
  /** 按筛选条件与数据权限导出 Excel */
  exportExcel(params: { keyword?: string; status?: string; region?: string }) {
    return downloadWithAuth('/api/sample/orders/export', '示例订单数据.xlsx', params)
  }
}
