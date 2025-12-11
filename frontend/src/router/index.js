import { createRouter, createWebHistory } from 'vue-router'
import ManageView from '@/views/ManageView.vue'
import ChatView from '@/views/ChatView.vue'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    { path: '/', redirect: '/chat' },
    { path: '/manage', component: ManageView },
    { path: '/chat', component: ChatView }
  ]
})

export default router