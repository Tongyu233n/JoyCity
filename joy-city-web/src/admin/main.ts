import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { createRouter, createWebHashHistory } from 'vue-router'
import 'element-plus/es/components/base/style/css'
import 'element-plus/es/components/dialog/style/css'
import 'element-plus/es/components/switch/style/css'
import '../styles/base.css'
import './workspace.css'
import App from './App.vue'
import { sections } from './sections'

const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    ...sections.map(({ path, label, load }) => ({ path, component: load, meta: { label } })),
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
  scrollBehavior: () => ({ top: 0 }),
})
router.afterEach((to) => {
  document.title = String(to.meta.label) + ' · 悦享同城工作台'
})
createApp(App).use(createPinia()).use(router).mount('#app')
