import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { getToken } from '../api/http'

const ADMIN_HOME = 'admin-questions'

/** 管理账号只停留管理端，普通用户只停留用户端 */
export const homeFor = (user) => (user?.role === 'ADMIN' ? { name: ADMIN_HOME } : { name: 'today' })

const routes = [
  { path: '/', redirect: '/today' },
  { path: '/login', name: 'login', component: () => import('../views/LoginView.vue'), meta: { public: true } },
  { path: '/today', name: 'today', component: () => import('../views/TodayView.vue') },
  { path: '/study', name: 'study', component: () => import('../views/StudyView.vue') },
  { path: '/study/session', name: 'session', component: () => import('../views/SessionView.vue') },
  { path: '/calendar', name: 'calendar', component: () => import('../views/CalendarView.vue') },
  { path: '/me', name: 'me', component: () => import('../views/MeView.vue') },
  {
    path: '/admin',
    component: () => import('../views/admin/AdminLayout.vue'),
    meta: { admin: true },
    children: [
      { path: '', redirect: '/admin/questions' },
      { path: 'questions', name: 'admin-questions', component: () => import('../views/admin/QuestionsView.vue') },
      { path: 'cards', name: 'admin-cards', component: () => import('../views/admin/CardsView.vue') },
      { path: 'project-cards', name: 'admin-project-cards', component: () => import('../views/admin/ProjectCardsView.vue') },
      { path: 'project-questions', name: 'admin-project-questions', component: () => import('../views/admin/ProjectQuestionsView.vue') },
      { path: 'users', name: 'admin-users', component: () => import('../views/admin/UsersView.vue') },
      { path: 'templates', name: 'admin-templates', component: () => import('../views/admin/TemplatesView.vue') }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/today' }
]

export const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 })
})

export default router

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  if (!auth.ready) await auth.restore()

  if (to.meta.public) {
    return getToken() && to.name === 'login' ? homeFor(auth.user) : true
  }
  if (!getToken()) {
    return { name: 'login', query: { next: to.fullPath } }
  }
  if (auth.isAdmin) {
    return to.meta.admin ? true : homeFor(auth.user)
  }
  if (to.meta.admin) {
    return { name: 'today' }
  }
  return true
})
