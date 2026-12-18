/**
 * 全局按钮级权限指令 v-perm：无对应权限码时自动从 DOM 移除目标按钮元素。
 */
import type { Directive } from 'vue'
import { useAuthStore } from '../stores/auth'

/** Vue 自定义权限指令 */
export const permDirective: Directive<HTMLElement, string | undefined> = {
  mounted(el, binding) {
    const authStore = useAuthStore()
    if (!authStore.hasPerm(binding.value)) {
      el.parentNode?.removeChild(el)
    }
  }
}
