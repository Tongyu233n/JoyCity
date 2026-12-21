import { createApp } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import { cities, useSettings, type City } from './stores/settings'
import { useAuth } from './stores/auth'
import { token } from './api/account'
import { router } from './router'
import './styles/base.css'

const pinia = createPinia()
const app = createApp(App).use(pinia)
const auth = useAuth(pinia)
const restore = auth.restore()
const settings = useSettings(pinia)
router.beforeEach(async (to) => {
  const city = to.query.city
  if (typeof city === 'string' && cities.includes(city as City)) settings.city = city as City
  if (
    ![
      'write',
      'messages',
      'profile',
      'subscriptions',
      'saved',
      'history',
      'orders',
      'checkout',
      'wallet',
      'bills',
      'bookings',
    ].includes(to.path.split('/')[1])
  )
    return true
  await restore
  if (!auth.profile || !token()) return { path: '/login', query: { next: to.fullPath } }
  return true
})
app.use(router).mount('#app')
