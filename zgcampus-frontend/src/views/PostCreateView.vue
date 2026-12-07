<template>
  <!-- 发帖 / 编辑帖子（同一个组件，靠路由有没有 id 区分） -->
  <div class="page-container">
    <div class="page-header">
      <h1 class="page-header__title">{{ isEdit ? '编辑帖子' : '发布帖子' }}</h1>
      <p class="page-header__subtitle">
        {{ isEdit ? '修改后保存，所有访客都会看到新内容' : '分享校园生活、二手好物或学习心得' }}
      </p>
    </div>

    <section class="app-card create-card" v-loading="pageLoading">
      <el-form :model="form" :rules="rules" ref="formRef" label-position="top">
        <el-form-item label="标题" prop="title">
          <el-input
            v-model="form.title"
            placeholder="请输入标题（100字以内）"
            maxlength="100"
            show-word-limit
          />
        </el-form-item>

        <el-form-item label="分类" prop="categoryId">
          <el-select v-model="form.categoryId" placeholder="请选择分类" style="width: 240px">
            <el-option v-for="cat in categories" :key="cat.id" :label="cat.name" :value="cat.id" />
          </el-select>
        </el-form-item>

        <el-form-item label="内容" prop="content">
          <el-input
            v-model="form.content"
            type="textarea"
            :rows="10"
            placeholder="请输入内容…"
          />
        </el-form-item>

        <!-- 配图上传 -->
        <el-form-item label="配图">
          <div class="uploader">
            <el-upload
              v-model:file-list="fileList"
              list-type="picture-card"
              :http-request="handleUpload"
              :on-success="handleUploadSuccess"
              :on-exceed="handleExceed"
              :limit="9"
              accept="image/jpeg,image/png,image/gif,image/webp"
            >
              <Icon name="plus" :size="22" />
            </el-upload>
            <p class="uploader__tip">支持 jpg / png / gif / webp，单张不超过 5MB，最多 9 张</p>
          </div>
        </el-form-item>

        <el-form-item class="create-card__actions">
          <el-button type="primary" :loading="loading" @click="handleSubmit">
            <Icon name="edit" :size="15" />
            {{ isEdit ? '保存修改' : '发布' }}
          </el-button>
          <el-button @click="router.back()">取消</el-button>
        </el-form-item>
      </el-form>
    </section>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { createPost, updatePost, getPostDetail } from '../api/post'
import { uploadImage } from '../api/file'
import { listCategories } from '../api/category'
import { useUserStore } from '../stores/user'
import Icon from '../components/Icon.vue'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const formRef = ref()
const loading = ref(false)
const pageLoading = ref(false)
const categories = ref([])

// 已选择/已上传的图片列表（el-upload 维护）
const fileList = ref([])

// 路由带 id → 编辑模式；不带 → 新建模式
const isEdit = computed(() => Boolean(route.params.id))

// 表单
const form = reactive({
  title: '',
  content: '',
  categoryId: null
})

const rules = {
  title: [{ required: true, message: '请输入标题', trigger: 'blur' }],
  content: [{ required: true, message: '请输入内容', trigger: 'blur' }],
  categoryId: [{ required: true, message: '请选择分类', trigger: 'change' }]
}

/**
 * 自定义上传：不用 el-upload 默认的 action 直传，
 * 而是走统一的 axios 实例 —— 这样才会自动带上 Authorization Token
 */
function handleUpload(options) {
  return uploadImage(options.file)
}

// 上传成功：把后端返回的 URL 挂到该文件项上，缩略图就能显示出来
function handleUploadSuccess(url, uploadFile) {
  uploadFile.url = url
}

// 超过 9 张的提示
function handleExceed() {
  ElMessage.warning('最多上传 9 张图片')
}

// 收集所有已上传成功的图片地址（还没传完的会被过滤掉）
function collectImages() {
  return fileList.value.map(item => item.url).filter(Boolean)
}

/**
 * 编辑模式：先把帖子原有内容回填到表单
 * 已有配图直接塞进 fileList，el-upload 会用它的 url 渲染缩略图
 */
async function loadPostForEdit() {
  pageLoading.value = true
  try {
    const detail = await getPostDetail(route.params.id)
    // 前端也做一次权限兜底（后端才是真正的防线）
    if (!userStore.isAdmin && userStore.userInfo?.id !== detail.userId) {
      ElMessage.error('只能编辑自己的帖子')
      router.replace(`/post/${route.params.id}`)
      return
    }
    form.title = detail.title
    form.content = detail.content
    form.categoryId = detail.categoryId
    fileList.value = (detail.images || []).map((url, index) => ({
      name: `配图${index + 1}`,
      url
    }))
  } finally {
    pageLoading.value = false
  }
}

// 提交：新建走 createPost，编辑走 updatePost
async function handleSubmit() {
  await formRef.value.validate()
  loading.value = true
  try {
    const payload = { ...form, images: collectImages() }
    if (isEdit.value) {
      await updatePost(route.params.id, payload)
      ElMessage.success('修改成功')
      // 回详情页，直接看到改完的效果
      router.push(`/post/${route.params.id}`)
    } else {
      await createPost(payload)
      ElMessage.success('发布成功')
      router.push('/')
    }
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  categories.value = await listCategories()
  if (isEdit.value) {
    await loadPostForEdit()
  }
})
</script>

<style scoped>
/* 页头 */
.page-header {
  margin-bottom: 20px;
}

.page-header__title {
  font-size: 24px;
  font-weight: 700;
}

.page-header__subtitle {
  margin-top: 6px;
  font-size: 13.5px;
  color: var(--color-text-muted);
}

/* 表单卡片 */
.create-card {
  max-width: 760px;
}

.create-card__actions {
  margin-top: 8px;
}

/* 图片上传 */
.uploader__tip {
  margin-top: 8px;
  font-size: 12.5px;
  color: var(--color-text-muted);
}

/* 上传框：圆角并与设计系统统一 */
.uploader :deep(.el-upload--picture-card),
.uploader :deep(.el-upload-list--picture-card .el-upload-list__item) {
  border-radius: var(--radius-md);
  width: 104px;
  height: 104px;
}

.uploader :deep(.el-upload--picture-card) {
  border: 1px dashed var(--color-border);
  color: var(--color-text-muted);
  background: var(--color-bg-soft);
  transition: all var(--transition-base);
}

.uploader :deep(.el-upload--picture-card:hover) {
  border-color: var(--color-primary);
  color: var(--color-primary);
  background: var(--color-primary-soft);
}

@media (max-width: 768px) {
  .create-card :deep(.el-select) {
    width: 100% !important;
  }
}
</style>