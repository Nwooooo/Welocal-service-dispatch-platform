import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from './stores/auth'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', component: () => import('./views/LoginView.vue') },
    { path: '/', redirect: '/board' },
    { path: '/board', component: () => import('./views/BoardView.vue'), meta: { title: '派单看板' } },
    { path: '/orders', component: () => import('./views/OrdersView.vue'), meta: { title: '订单' } },
    { path: '/catalog', component: () => import('./views/CatalogView.vue'), meta: { title: '服务与定价' } },
    { path: '/technicians', component: () => import('./views/TechniciansView.vue'), meta: { title: '师傅' } },
    { path: '/settlements', component: () => import('./views/SettlementsView.vue'), meta: { title: '对账报表' } },
  ],
})

router.beforeEach((to) => {
  const auth = useAuthStore()
  if (to.path !== '/login' && !auth.isLoggedIn) return '/login'
  if (to.path === '/login' && auth.isLoggedIn) return '/board'
  return true
})

export default router
