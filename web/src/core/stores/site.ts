/**
 * 公开站点配置状态仓库：
 * 启动时从后端 /api/system/configs/public 拉取系统名称与副标题，供登录页、侧边栏品牌与浏览器标题实时联动。
 */
import { defineStore } from 'pinia'
import { ref } from 'vue'
import { systemApi } from '../api/system'

export const useSiteStore = defineStore('site', () => {
  const title = ref('VibeBoot')
  const subtitle = ref('AI-Native Java 应用脚手架')
  const loaded = ref(false)

  /** 同步更新浏览器标签页标题 */
  function syncDocumentTitle() {
    document.title = subtitle.value ? `${title.value} · ${subtitle.value}` : title.value
  }

  /** 首次加载公开站点配置（已加载则直接复用） */
  async function load() {
    if (loaded.value) return
    await refresh()
  }

  /** 强制重新拉取公开站点配置并刷新页面标题 */
  async function refresh() {
    try {
      const cfg = await systemApi.getPublicConfigs()
      if (cfg['site.title']) {
        title.value = cfg['site.title']
      }
      if (cfg['site.subtitle']) {
        subtitle.value = cfg['site.subtitle']
      }
      loaded.value = true
      syncDocumentTitle()
    } catch {
      // 拉取失败时保留默认站点标题
      syncDocumentTitle()
    }
  }

  return {
    title,
    subtitle,
    loaded,
    load,
    refresh
  }
})
