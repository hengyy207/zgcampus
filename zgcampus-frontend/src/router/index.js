import { createRouter, createWebHistory } from 'vue-router'

// 路由配置
const routes = [
  { path: '/', name: 'Home', component: () => import('../views/HomeView.vue') },
  { path: '/login', name: 'Login', component: () => import('../views/LoginView.vue') },
  { path: '/register', name: 'Register', component: () => import('../views/RegisterView.vue') },
  { path: '/post/:id', name: 'PostDetail', component: () => import('../views/PostDetailView.vue') },
  {
    // 编辑帖子：复用发帖页组件，路由带 id 即进入"编辑模式"
    path: '/post/:id/edit',
    name: 'PostEdit',
    component: () => import('../views/PostCreateView.vue'),
    meta: { requiresAuth: true }
  },
  {
    path: '/post-create',
    name: 'PostCreate',
    component: () => import('../views/PostCreateView.vue'),
    meta: { requiresAuth: true } // 需要登录
  },
  {
    path: '/profile',
    name: 'Profile',
    component: () => import('../views/ProfileView.vue'),
    meta: { requiresAuth: true }
  },
  {
    path: '/admin',
    name: 'Admin',
    component: () => import('../views/AdminView.vue'),
    meta: { requiresAuth: true, requiresAdmin: true } // 需要管理员
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

// 路由守卫：登录和权限检查
router.beforeEach((to, from, next) => {
  const token = localStorage.getItem('token')
  const userInfo = JSON.parse(localStorage.getItem('userInfo') || 'null')

  if (to.meta.requiresAuth && !token) {
    // 未登录访问需要登录的页面 → 去登录页
    next('/login')
  } else if (to.meta.requiresAdmin && userInfo?.role !== 'ADMIN') {
    // 非管理员访问后台 → 回首页
    next('/')
  } else {
    next()
  }
})

export default router
