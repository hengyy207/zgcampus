<template>
  <!-- 顶部导航栏：Logo 突出 / 发帖主按钮 / 账户区分组 -->
  <header class="navbar">
    <div class="navbar__inner">
      <!-- 品牌区：图标 + 加粗标题 -->
      <router-link to="/" class="navbar__brand">
        <span class="navbar__logo">
          <Icon name="book" :size="20" />
        </span>
        <span class="navbar__title">
          <span class="navbar__title-brand">ZGcampus</span>
          <span class="navbar__title-text">校园论坛</span>
        </span>
      </router-link>

      <!-- 操作区 -->
      <nav class="navbar__actions">
        <template v-if="userStore.isLoggedIn">
          <!-- 发帖：醒目的主按钮 -->
          <el-button type="primary" class="navbar__post-btn" @click="router.push('/post-create')">
            <Icon name="edit" :size="15" />
            发帖
          </el-button>

          <!-- 账户区分组：后台管理 / 用户信息 / 退出 -->
          <div class="navbar__account">
            <router-link v-if="userStore.isAdmin" to="/admin" class="navbar__link">
              <Icon name="shield" :size="15" />
              后台管理
            </router-link>

            <router-link to="/profile" class="navbar__user" title="个人中心">
              <span class="navbar__avatar">{{ avatarText }}</span>
              <span class="navbar__username">{{ userStore.userInfo?.username }}</span>
            </router-link>

            <!-- 退出：低视觉权重 -->
            <button class="navbar__logout" @click="handleLogout">
              <Icon name="logout" :size="15" />
              退出
            </button>
          </div>
        </template>

        <!-- 未登录：登录 / 注册 -->
        <template v-else>
          <el-button class="navbar__login-btn" @click="router.push('/login')">登录</el-button>
          <el-button type="primary" @click="router.push('/register')">注册</el-button>
        </template>
      </nav>
    </div>
  </header>
</template>

<script setup>
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '../stores/user'
import Icon from './Icon.vue'

const router = useRouter()
const userStore = useUserStore()

// 头像占位：用户名首字符
const avatarText = computed(() => {
  return (userStore.userInfo?.username || '?').charAt(0).toUpperCase()
})

// 退出登录
async function handleLogout() {
  // 这里会先请求后端把 Token 作废，再清本地状态
  await userStore.logout()
  ElMessage.success('已退出登录')
  router.push('/')
}
</script>

<style scoped>
/* ---------- 导航栏容器：毛玻璃悬浮 ---------- */
.navbar {
  position: sticky;
  top: 0;
  z-index: 100;
  height: var(--navbar-height);
  background: rgba(255, 255, 255, 0.92);
  backdrop-filter: blur(12px);
  -webkit-backdrop-filter: blur(12px);
  box-shadow: 0 1px 0 rgba(31, 45, 61, 0.05), var(--shadow-xs);
}

.navbar__inner {
  max-width: var(--container-width);
  height: 100%;
  margin: 0 auto;
  padding: 0 20px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

/* ---------- 品牌区 ---------- */
.navbar__brand {
  display: flex;
  align-items: center;
  gap: 10px;
  color: inherit;
}

.navbar__logo {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: var(--color-primary);
  color: #fff;
  box-shadow: var(--shadow-primary);
}

.navbar__title {
  display: flex;
  align-items: baseline;
  gap: 6px;
  font-size: 18px;
  letter-spacing: 0.2px;
}

/* 品牌名加粗突出 */
.navbar__title-brand {
  font-size: 19px;
  font-weight: 700;
  color: var(--color-primary);
}

.navbar__title-text {
  font-size: 17px;
  font-weight: 700;
  color: var(--color-text-title);
}

/* ---------- 操作区 ---------- */
.navbar__actions {
  display: flex;
  align-items: center;
  gap: 14px;
}

.navbar__post-btn {
  font-weight: 500;
  padding: 9px 20px;
}

/* 账户区分组：浅底胶囊容器 */
.navbar__account {
  display: flex;
  align-items: center;
  gap: 4px;
  margin-left: 6px;
  padding: 4px;
  border-radius: var(--radius-pill);
  background: var(--color-bg-soft);
}

.navbar__link {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 6px 12px;
  border-radius: var(--radius-pill);
  font-size: 13.5px;
  color: var(--color-text-body);
  transition: all var(--transition-base);
}

.navbar__link:hover {
  color: var(--color-primary);
  background: var(--color-primary-soft);
}

/* 用户信息（头像 + 名字） */
.navbar__user {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 4px 12px 4px 4px;
  border-radius: var(--radius-pill);
  color: var(--color-text-title);
  transition: all var(--transition-base);
}

.navbar__user:hover {
  background: var(--color-bg-surface);
  box-shadow: var(--shadow-xs);
}

.navbar__avatar {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: var(--color-primary);
  color: #fff;
  font-size: 13px;
  font-weight: 600;
}

.navbar__username {
  max-width: 110px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13.5px;
  font-weight: 500;
}

/* 退出：低视觉权重 */
.navbar__logout {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 6px 12px;
  border: none;
  background: transparent;
  border-radius: var(--radius-pill);
  font-size: 13.5px;
  color: var(--color-text-muted);
  cursor: pointer;
  transition: all var(--transition-base);
}

.navbar__logout:hover {
  color: var(--color-danger);
  background: var(--color-danger-soft);
}

/* 未登录态的登录按钮 */
.navbar__login-btn {
  color: var(--color-text-body);
}

/* ---------- 响应式 ---------- */
@media (max-width: 768px) {
  .navbar {
    height: auto;
    min-height: var(--navbar-height);
  }

  .navbar__inner {
    flex-wrap: wrap;
    padding: 10px 16px;
  }

  .navbar__title-brand {
    font-size: 17px;
  }

  .navbar__title-text {
    font-size: 15px;
  }

  .navbar__username {
    display: none;
  }

  .navbar__post-btn {
    padding: 8px 14px;
  }
}
</style>
