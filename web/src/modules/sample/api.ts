/**
 * 示例订单业务模块前端 API 封装。
 */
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
  }
}
