<template>
  <!-- 登录页 -->
  <div class="page-container auth-page">
    <!-- 背景装饰光斑 -->
    <div class="auth-page__glow auth-page__glow--left" />
    <div class="auth-page__glow auth-page__glow--right" />

    <section class="auth-card">
      <!-- 品牌标识 -->
      <div class="auth-card__brand">
        <span class="auth-card__logo">
          <Icon name="book" :size="24" />
        </span>
        <h1 class="auth-card__title">欢迎回来</h1>
        <p class="auth-card__subtitle">登录 ZGcampus，参与校园讨论</p>
      </div>

      <el-form :model="form" :rules="rules" ref="formRef" label-width="0" @submit.prevent>
        <el-form-item prop="username">
          <el-input v-model="form.username" placeholder="用户名" size="large">
            <template #prefix>
              <Icon name="user" :size="16" />
            </template>
          </el-input>
        </el-form-item>
        <el-form-item prop="password">
          <el-input
            v-model="form.password"
            type="password"
            placeholder="密码"
            size="large"
            show-password
            @keyup.enter="handleLogin"
          >
            <template #prefix>
              <Icon name="shield" :size="16" />
            </template>
          </el-input>
        </el-form-item>
        <el-form-item>
          <el-button
            class="auth-card__submit"
            type="primary"
            size="large"
            :loading="loading"
            @click="handleLogin"
          >
            登录
          </el-button>
        </el-form-item>
      </el-form>

      <p class="auth-card__footer">
        还没有账号？
        <router-link to="/register">立即注册</router-link>
      </p>
    </section>
  </div>
</template>

<script setup>
import { ref, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '../stores/user'
import Icon from '../components/Icon.vue'

const router = useRouter()
const userStore = useUserStore()

const formRef = ref()
const loading = ref(false)

// 登录表单
const form = reactive({
  username: '',
  password: ''
})

// 表单校验规则
const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

// 提交登录
async function handleLogin() {
  await formRef.value.validate()
  loading.value = true
  try {
    await userStore.login(form)
    ElMessage.success('登录成功')
    router.push('/')
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
/* ---------- 页面布局 ---------- */
.auth-page {
  position: relative;
  display: flex;
  justify-content: center;
  padding-top: 72px;
  overflow: hidden;
}

/* 背景装饰光斑（极淡，不喧宾夺主） */
.auth-page__glow {
  position: absolute;
  width: 420px;
  height: 420px;
  border-radius: 50%;
  pointer-events: none;
  z-index: 0;
}

.auth-page__glow--left {
  top: -120px;
  left: -120px;
  background: radial-gradient(circle, rgba(37, 99, 235, 0.1), transparent 70%);
}

.auth-page__glow--right {
  bottom: -160px;
  right: -120px;
  background: radial-gradient(circle, rgba(234, 133, 9, 0.08), transparent 70%);
}

/* ---------- 卡片 ---------- */
.auth-card {
  position: relative;
  z-index: 1;
  width: 400px;
  background: var(--color-bg-surface);
  border-radius: 20px;
  padding: 40px 36px 32px;
  box-shadow: var(--shadow-md), 0 0 0 1px rgba(31, 45, 61, 0.03);
}

/* 品牌区 */
.auth-card__brand {
  text-align: center;
  margin-bottom: 28px;
}

.auth-card__logo {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 52px;
  height: 52px;
  border-radius: 14px;
  background: var(--color-primary);
  color: #fff;
  box-shadow: var(--shadow-primary);
  margin-bottom: 14px;
}

.auth-card__title {
  font-size: 24px;
  font-weight: 700;
  color: var(--color-text-title);
}

.auth-card__subtitle {
  margin-top: 6px;
  font-size: 13.5px;
  color: var(--color-text-muted);
}

/* 提交按钮：全宽胶囊 */
.auth-card__submit {
  width: 100%;
  padding: 12px 0;
  font-size: 15px;
  border-radius: var(--radius-pill);
}

/* 底部切换文案 */
.auth-card__footer {
  text-align: center;
  font-size: 13.5px;
  color: var(--color-text-muted);
}

/* ---------- 响应式 ---------- */
@media (max-width: 768px) {
  .auth-page {
    padding-top: 40px;
  }

  .auth-card {
    width: 100%;
    padding: 32px 24px 28px;
  }
}
</style>
