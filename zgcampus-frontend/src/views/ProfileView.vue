<template>
  <!-- 个人中心页 -->
  <div class="page-container">
    <!-- 个人信息卡 -->
    <section class="app-card profile-hero">
      <!-- 头像：点击可直接上传更换 -->
      <el-upload
        class="avatar-uploader"
        :show-file-list="false"
        :http-request="handleAvatarUpload"
        :on-success="handleAvatarSuccess"
        accept="image/jpeg,image/png,image/gif,image/webp"
      >
        <div class="profile-hero__avatar" v-loading="avatarUploading">
          <img v-if="userStore.userInfo?.avatar" :src="userStore.userInfo.avatar" alt="头像" />
          <span v-else>{{ avatarText }}</span>
          <div class="profile-hero__avatar-mask">更换头像</div>
        </div>
      </el-upload>

      <div class="profile-hero__info">
        <div class="profile-hero__name-row">
          <h1 class="profile-hero__name">{{ userStore.userInfo?.username }}</h1>
          <span class="badge" :class="userStore.isAdmin ? 'badge--admin' : 'badge--user'">
            {{ userStore.isAdmin ? '管理员' : '普通用户' }}
          </span>
        </div>
        <div class="profile-hero__meta">
          <span class="meta-item">
            <Icon name="user" :size="14" />
            用户ID：{{ userStore.userInfo?.id }}
          </span>
          <span class="meta-item">
            <Icon name="clock" :size="14" />
            注册于 {{ formatTime(userStore.userInfo?.createTime) }}
          </span>
        </div>
      </div>
    </section>

    <!-- 资料设置 / 我的帖子 / 我的评论 -->
    <section class="app-card profile-body">
      <el-tabs v-model="activeTab">
        <el-tab-pane label="修改资料" name="profile">
          <el-form :model="form" label-position="top" class="profile-edit">
            <el-form-item label="头像链接">
              <el-input v-model="form.avatar" placeholder="也可以直接点上方头像上传，或在此粘贴图片 URL" />
            </el-form-item>
            <el-form-item label="性别">
              <el-radio-group v-model="form.gender">
                <el-radio :value="0">保密</el-radio>
                <el-radio :value="1">男</el-radio>
                <el-radio :value="2">女</el-radio>
              </el-radio-group>
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="loading" @click="handleSave">保存修改</el-button>
            </el-form-item>
          </el-form>
        </el-tab-pane>

        <el-tab-pane label="我的帖子" name="posts">
          <!-- v-if 让面板每次切回来都重新加载，编辑/删除后数据才是最新的 -->
          <MyPostsPanel v-if="activeTab === 'posts'" />
        </el-tab-pane>

        <el-tab-pane label="我的评论" name="comments">
          <MyCommentsPanel v-if="activeTab === 'comments'" />
        </el-tab-pane>
      </el-tabs>
    </section>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { updateUserInfo } from '../api/user'
import { uploadImage } from '../api/file'
import { useUserStore } from '../stores/user'
import { formatTime } from '../utils/format'
import Icon from '../components/Icon.vue'
import MyPostsPanel from '../components/MyPostsPanel.vue'
import MyCommentsPanel from '../components/MyCommentsPanel.vue'

const userStore = useUserStore()
const loading = ref(false)
const avatarUploading = ref(false)

// 当前 Tab：profile 资料 / posts 我的帖子 / comments 我的评论
const activeTab = ref('profile')

// 头像占位：用户名首字符
const avatarText = computed(() => {
  return (userStore.userInfo?.username || '?').charAt(0).toUpperCase()
})

// 修改资料表单
const form = reactive({
  avatar: '',
  gender: 0
})

/**
 * 头像上传：同样走统一 axios 实例（自动带 Token）
 */
function handleAvatarUpload(options) {
  avatarUploading.value = true
  return uploadImage(options.file).finally(() => {
    avatarUploading.value = false
  })
}

// 头像上传成功 → 直接保存到用户资料并刷新本地状态
async function handleAvatarSuccess(url) {
  form.avatar = url
  try {
    await updateUserInfo({ avatar: url, gender: form.gender })
    await userStore.fetchUserInfo()
    ElMessage.success('头像已更新')
  } catch (e) {
    ElMessage.error('头像保存失败，请重试')
  }
}

// 保存修改
async function handleSave() {
  loading.value = true
  try {
    await updateUserInfo(form)
    // 刷新本地用户信息
    await userStore.fetchUserInfo()
    ElMessage.success('保存成功')
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  // 用当前用户信息初始化表单
  form.avatar = userStore.userInfo?.avatar || ''
  form.gender = userStore.userInfo?.gender ?? 0
})
</script>

<style scoped>
/* ---------- 个人信息卡 ---------- */
.profile-hero {
  display: flex;
  align-items: center;
  gap: 22px;
  padding: 28px 32px;
}

/* 头像 */
.profile-hero__avatar {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 72px;
  height: 72px;
  flex-shrink: 0;
  border-radius: 50%;
  background: var(--color-primary);
  color: #fff;
  font-size: 28px;
  font-weight: 600;
  overflow: hidden;
  box-shadow: var(--shadow-primary);
}

.profile-hero__avatar {
  position: relative;
  cursor: pointer;
}

.profile-hero__avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

/* 头像悬停遮罩：提示可点击更换 */
.profile-hero__avatar-mask {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  background: rgba(31, 45, 61, 0.55);
  color: #fff;
  font-size: 12px;
  opacity: 0;
  transition: opacity var(--transition-base);
}

.profile-hero__avatar:hover .profile-hero__avatar-mask {
  opacity: 1;
}

/* el-upload 包裹层不要影响原有布局 */
.avatar-uploader :deep(.el-upload) {
  display: block;
}

.profile-hero__info {
  flex: 1;
  min-width: 0;
}

.profile-hero__name-row {
  display: flex;
  align-items: center;
  gap: 12px;
}

.profile-hero__name {
  font-size: 22px;
  font-weight: 700;
}

.profile-hero__meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 16px;
  margin-top: 10px;
}

/* ---------- Tab 卡片 ---------- */
.profile-body {
  margin-top: 16px;
}

/* 资料表单限制宽度，避免输入框拉得过长 */
.profile-edit {
  max-width: 480px;
  padding-top: 6px;
}

/* ---------- 响应式 ---------- */
@media (max-width: 768px) {
  .profile-hero {
    flex-direction: column;
    text-align: center;
    padding: 24px 20px;
  }

  .profile-hero__name-row,
  .profile-hero__meta {
    justify-content: center;
  }
}
</style>