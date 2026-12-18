/**
 * 全局统一消息提示封装，规范警告、成功与失败提示风格（禁止直接使用浏览器原生 alert）。
 */
import { ElMessage } from 'element-plus'

/** 统一消息提示工具 */
export const uiNotify = {
  /** 操作成功提示 */
  success(message: string) {
    ElMessage.success({ message, showClose: true })
  },
  /** 警告提示 */
  warn(message: string) {
    ElMessage.warning({ message, showClose: true })
  },
  /** 失败/错误提示 */
  error(message: string) {
    ElMessage.error({ message, showClose: true })
  }
}
