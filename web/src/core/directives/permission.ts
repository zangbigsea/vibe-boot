/**
 * 全局按钮级权限指令 v-perm：
 * 默认保留无权限按钮并置为禁用态（disabled）；若使用 v-perm.hide 则直接移除 DOM。
 */
import type { Directive } from 'vue'
import { useAuthStore } from '../stores/auth'

/** 阻止无权限元素响应点击事件 */
function blockClick(e: Event) {
  e.preventDefault()
  e.stopImmediatePropagation()
}

/** Vue 自定义权限指令 */
export const permDirective: Directive<HTMLElement, string | undefined> = {
  mounted(el, binding) {
    const authStore = useAuthStore()
    if (!authStore.hasPerm(binding.value)) {
      if (binding.modifiers.hide) {
        el.parentNode?.removeChild(el)
        return
      }
      el.setAttribute('disabled', 'true')
      el.setAttribute('aria-disabled', 'true')
      el.setAttribute('title', '当前账号无此操作权限')
      el.classList.add('is-disabled')
      el.style.pointerEvents = 'none'
      el.addEventListener('click', blockClick, true)
    }
  }
}
