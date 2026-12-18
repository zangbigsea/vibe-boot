/**
 * 前端应用启动入口：初始化 Vue 实例、Pinia 状态管理、路由、Element Plus 组件库、图标与全局权限指令。
 */
import { createApp } from 'vue'
import { createPinia } from 'pinia'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import * as ElementPlusIconsVue from '@element-plus/icons-vue'

import App from './App.vue'
import router from './core/router'
import { permDirective } from './core/directives/permission'
import './styles/main.css'

const app = createApp(App)

app.use(createPinia())
app.use(router)
app.use(ElementPlus, { locale: zhCn })
app.directive('perm', permDirective)

// 全局注册 Element Plus 图标组件，支持菜单动态按名称渲染图标
for (const [key, component] of Object.entries(ElementPlusIconsVue)) {
  app.component(key, component)
}

app.mount('#app')
