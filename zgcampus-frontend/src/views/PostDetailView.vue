<template>
  <!-- 帖子详情页 -->
  <div class="page-container" v-if="post">
    <!-- 返回链接 -->
    <router-link to="/" class="back-link">
      <Icon name="arrow-left" :size="15" />
      返回帖子列表
    </router-link>

    <!-- 帖子主体 -->
    <article class="post-detail app-card">
      <header class="post-detail__header">
        <div class="post-detail__title-row">
          <h1 class="post-detail__title">{{ post.title }}</h1>
          <!-- 本人或管理员可见：编辑 / 删除；其他登录用户可见：举报 -->
          <div class="post-detail__actions">
            <el-button v-if="canEdit" text @click="router.push(`/post/${post.id}/edit`)">
              <Icon name="edit" :size="15" />
              编辑
            </el-button>
            <el-button v-if="canEdit" type="danger" text @click="handleDeletePost">
              <Icon name="trash" :size="15" />
              删除
            </el-button>
            <el-button v-if="canReport" text class="report-trigger" @click="openReport">
              <Icon name="shield" :size="15" />
              举报
            </el-button>
          </div>
        </div>

        <!-- 元信息 -->
        <div class="post-detail__meta">
          <span class="badge" :class="badgeClassOf(post.category)">{{ post.category }}</span>
          <span class="meta-item">
            <Icon name="user" :size="14" />
            {{ post.author }}
          </span>
          <span class="meta-item">
            <Icon name="clock" :size="14" />
            {{ formatTime(post.createTime) }}
          </span>
          <span class="meta-item">
            <Icon name="eye" :size="14" />
            {{ post.viewCount }} 浏览
          </span>
        </div>
      </header>

      <!-- 审核状态提示：作者本人或管理员能看到，其他人后端直接 404 了 -->
      <div v-if="post.status === 1" class="audit-hint">
        <Icon name="shield" :size="15" />
        <span>
          该帖子因被举报较多，正在等待管理员审核，当前仅你和管理员可见。
          审核通过后会自动恢复展示。
        </span>
      </div>

      <!-- 内容 -->
      <div class="post-detail__content">{{ post.content }}</div>

      <!-- 配图（点击可放大预览） -->
      <div v-if="post.images && post.images.length" class="post-detail__images">
        <el-image
          v-for="(img, index) in post.images"
          :key="index"
          :src="img"
          :preview-src-list="post.images"
          :initial-index="index"
          fit="cover"
          preview-teleported
          class="post-detail__image"
        />
      </div>

      <!-- 点赞按钮 -->
      <footer class="post-detail__footer">
        <button
          class="like-btn"
          :class="{ 'like-btn--active': post.liked }"
          :aria-pressed="post.liked"
          @click="handleToggleLike"
        >
          <Icon name="like" :size="18" />
          <span>{{ post.liked ? '已赞' : '点赞' }}</span>
          <span class="like-btn__count">{{ post.likeCount }}</span>
        </button>
      </footer>
    </article>

    <!-- 评论区 -->
    <section class="comments app-card">
      <h2 class="comments__title">
        <Icon name="comment" :size="18" />
        评论
        <span class="comments__count">{{ commentTotal }}</span>
      </h2>

      <!-- 发表评论 -->
      <div v-if="userStore.isLoggedIn" class="comment-editor">
        <el-input
          v-model="commentContent"
          type="textarea"
          :rows="3"
          placeholder="写下你的评论…"
          maxlength="500"
          show-word-limit
        />
        <div class="comment-editor__actions">
          <el-button type="primary" :loading="commentLoading" @click="handleAddComment">
            发表评论
          </el-button>
        </div>
      </div>
      <!-- 未登录引导 -->
      <div v-else class="comment-login-tip">
        <router-link to="/login">登录</router-link>
        后才能评论
      </div>

      <!-- 评论列表（分页拉取，最新评论在最前） -->
      <div class="comment-list" v-loading="commentListLoading">
        <article v-for="comment in comments" :key="comment.id" class="comment-item">
          <!-- 头像占位 -->
          <div class="comment-item__avatar">{{ firstChar(comment.username) }}</div>
          <div class="comment-item__body">
            <div class="comment-item__head">
              <span class="comment-item__name">{{ comment.username }}</span>
              <span class="comment-item__aside">
                <span class="comment-item__time">{{ formatTime(comment.createTime) }}</span>
                <!-- 本人或管理员可删除评论 -->
                <button
                  v-if="userStore.isAdmin || userStore.userInfo?.id === comment.userId"
                  class="comment-item__delete"
                  @click="handleDeleteComment(comment.id)"
                >
                  删除
                </button>
              </span>
            </div>
            <p class="comment-item__content">{{ comment.content }}</p>
          </div>
        </article>
      </div>
      <el-empty
        v-if="!commentListLoading && commentTotal === 0"
        class="comments__empty"
        description="还没有评论，来抢沙发～"
        :image-size="72"
      />

      <!-- 评论分页：只显示页码，不显示每页条数选择（评论每页固定 10 条） -->
      <div v-if="commentTotal > commentSize" class="comments__pager">
        <el-pagination
          v-model:current-page="commentPage"
          :page-size="commentSize"
          :total="commentTotal"
          layout="prev, pager, next"
          @current-change="loadComments"
        />
      </div>
    </section>

    <!-- 举报弹窗：理由必选，补充说明选填 -->
    <el-dialog v-model="reportVisible" title="举报该内容" width="440px" append-to-body>
      <el-form label-position="top">
        <el-form-item label="举报理由">
          <el-radio-group v-model="reportForm.reason" class="report-reasons">
            <el-radio
              v-for="item in REPORT_REASONS"
              :key="item.value"
              :value="item.value"
              border
            >
              {{ item.label }}
            </el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="补充说明（选填）">
          <el-input
            v-model="reportForm.detail"
            type="textarea"
            :rows="3"
            maxlength="200"
            show-word-limit
            placeholder="描述具体问题，方便管理员判断"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="reportVisible = false">取消</el-button>
        <el-button type="primary" :loading="reportLoading" @click="submitReport">
          提交举报
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getPostDetail, deletePost } from '../api/post'
import { addComment, deleteComment, pageComments } from '../api/comment'
import { toggleLike } from '../api/like'
import { createReport } from '../api/report'
import { useUserStore } from '../stores/user'
import { formatTime, badgeClassOf } from '../utils/format'
import Icon from '../components/Icon.vue'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const post = ref(null)

// 评论区：与帖子详情分开管理
// 评论列表不再跟着详情接口一次性返回，改为独立分页拉取
const comments = ref([])
const commentTotal = ref(0)
const commentPage = ref(1)
const commentSize = 10
const commentListLoading = ref(false)

// 发表评论按钮的 loading
const commentContent = ref('')
const commentLoading = ref(false)

// 当前用户是否可编辑/删除帖子（本人或管理员，与后端权限口径一致）
const canEdit = computed(() => {
  if (!userStore.isLoggedIn || !post.value) return false
  return userStore.isAdmin || userStore.userInfo?.id === post.value.userId
})

// ---------- 举报 ----------
// 举报理由的可选项：value 必须和后端 ReportReason 枚举名一致，
// 后端负责把它翻译成中文落库/展示，前端只传"代码"
const REPORT_REASONS = [
  { value: 'SPAM', label: '垃圾广告' },
  { value: 'ABUSE', label: '辱骂攻击' },
  { value: 'PORN', label: '色情低俗' },
  { value: 'ILLEGAL', label: '违法违规' },
  { value: 'OTHER', label: '其他' }
]

const reportVisible = ref(false)
const reportLoading = ref(false)
const reportForm = ref({ reason: 'SPAM', detail: '' })

// 能举报的前提：已登录 + 不是作者本人 + 帖子状态正常
// （待审核的帖子后端只对作者和管理员可见，别人也进不来这个页面）
const canReport = computed(() => {
  if (!userStore.isLoggedIn || !post.value) return false
  if (userStore.userInfo?.id === post.value.userId) return false
  return post.value.status !== 1 && post.value.status !== 2
})

function openReport() {
  reportForm.value = { reason: 'SPAM', detail: '' }
  reportVisible.value = true
}

async function submitReport() {
  reportLoading.value = true
  try {
    await createReport({
      postId: post.value.id,
      reason: reportForm.value.reason,
      detail: reportForm.value.detail?.trim() || undefined
    })
    ElMessage.success('举报已提交，管理员会尽快处理')
    reportVisible.value = false
  } finally {
    reportLoading.value = false
  }
}

// 评论头像占位：用户名首字符
function firstChar(name) {
  return (name || '?').charAt(0).toUpperCase()
}

// 加载帖子详情
async function loadPost() {
  post.value = await getPostDetail(route.params.id)
}

// 加载当前页评论（切换页码时 el-pagination 已经把 commentPage 改好了）
async function loadComments() {
  commentListLoading.value = true
  try {
    const data = await pageComments({
      postId: Number(route.params.id),
      page: commentPage.value,
      size: commentSize
    })
    comments.value = data.records
    // 总数以分页接口为准，这样"评论 N"这个数字和下面的列表永远是一致的
    commentTotal.value = data.total
  } finally {
    commentListLoading.value = false
  }
}

// 点赞 / 取消点赞
async function handleToggleLike() {
  if (!userStore.isLoggedIn) {
    ElMessage.warning('请先登录')
    router.push('/login')
    return
  }
  const data = await toggleLike(route.params.id)
  post.value.liked = data.liked
  post.value.likeCount = data.likeCount
}

// 发表评论
async function handleAddComment() {
  if (!commentContent.value.trim()) {
    ElMessage.warning('请输入评论内容')
    return
  }
  commentLoading.value = true
  try {
    await addComment({ postId: Number(route.params.id), content: commentContent.value.trim() })
    ElMessage.success('评论成功')
    commentContent.value = ''
    // 评论按时间倒序，所以刚发的评论在第 1 页第一条，直接跳回第 1 页就能看到
    commentPage.value = 1
    await loadComments()
    // 这里不再重新拉帖子详情：
    // 1. 详情里的评论数展示已经改成用分页接口的 total，不会过期
    // 2. 重新拉详情会让浏览量凭空 +1，把浏览统计搞脏
  } finally {
    commentLoading.value = false
  }
}

// 删除评论
async function handleDeleteComment(id) {
  await ElMessageBox.confirm('确定删除这条评论吗？', '提示', { type: 'warning' })
  await deleteComment(id)
  ElMessage.success('删除成功')
  // 删掉的是当前页最后一条时，往前退一页，否则会停在空白页上
  if (comments.value.length === 1 && commentPage.value > 1) {
    commentPage.value -= 1
  }
  await loadComments()
}

// 删除帖子
async function handleDeletePost() {
  await ElMessageBox.confirm('确定删除这篇帖子吗？', '提示', { type: 'warning' })
  await deletePost(route.params.id)
  ElMessage.success('删除成功')
  router.push('/')
}

onMounted(() => {
  // 详情和评论并行请求，页面加载更快
  loadPost()
  loadComments()
})
</script>

<style scoped>
/* ---------- 审核状态提示条 ---------- */
.audit-hint {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  margin: 4px 0 16px;
  padding: 12px 14px;
  border-radius: var(--radius-md);
  background: var(--el-color-warning-light-9, #fdf6ec);
  border: 1px solid var(--el-color-warning-light-7, #faecd8);
  color: var(--el-color-warning, #ea8509);
  font-size: 13px;
  line-height: 1.65;
}

/* 举报按钮：弱化处理，避免和点赞抢视觉焦点 */
.report-trigger {
  color: var(--color-text-muted);
}

.report-trigger:hover {
  color: var(--color-danger);
}

/* 举报理由：五个选项横向排布，窄屏自动换行 */
.report-reasons {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.report-reasons :deep(.el-radio) {
  margin-right: 0;
}

/* ---------- 返回链接 ---------- */
.back-link {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  margin-bottom: 16px;
  font-size: 13.5px;
  color: var(--color-text-muted);
  transition: color var(--transition-base);
}

.back-link:hover {
  color: var(--color-primary);
}

/* ---------- 帖子主体 ---------- */
.post-detail {
  padding: 28px 32px;
}

.post-detail__title-row {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
}

.post-detail__title {
  font-size: 26px;
  font-weight: 700;
  line-height: 1.4;
}

/* 编辑/删除操作区 */
.post-detail__actions {
  display: flex;
  align-items: center;
  gap: 4px;
  flex-shrink: 0;
  margin-top: 4px;
}

/* 元信息行 */
.post-detail__meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 16px;
  margin-top: 14px;
}

/* 正文 */
.post-detail__content {
  margin: 22px 0;
  font-size: 15px;
  line-height: 1.9;
  color: var(--color-text-body);
  white-space: pre-wrap;
  word-break: break-word;
}

/* 配图区：自适应网格 */
.post-detail__images {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(180px, 1fr));
  gap: 12px;
  margin: 4px 0 22px;
}

.post-detail__image {
  width: 100%;
  height: 180px;
  border-radius: var(--radius-md);
  overflow: hidden;
  cursor: zoom-in;
  background: var(--color-bg-soft);
}

/* 点赞区 */
.post-detail__footer {
  display: flex;
  justify-content: center;
  padding-top: 20px;
  border-top: 1px solid var(--color-border-faint);
}

/* 点赞按钮：激活态主色实心 */
.like-btn {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 10px 26px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-pill);
  background: var(--color-bg-surface);
  color: var(--color-text-body);
  font-size: 15px;
  font-weight: 500;
  cursor: pointer;
  transition: all var(--transition-base);
}

.like-btn:hover {
  color: var(--color-primary);
  border-color: var(--color-primary-border);
  background: var(--color-primary-soft);
}

.like-btn:active {
  transform: scale(0.95);
}

.like-btn--active {
  color: #fff;
  background: var(--color-primary);
  border-color: var(--color-primary);
  box-shadow: var(--shadow-primary);
}

.like-btn--active:hover {
  color: #fff;
  background: var(--color-primary-hover);
  border-color: var(--color-primary-hover);
}

.like-btn__count {
  font-variant-numeric: tabular-nums;
}

/* ---------- 评论区 ---------- */
.comments {
  margin-top: 16px;
}

.comments__title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 18px;
  font-weight: 600;
  margin-bottom: 18px;
}

.comments__count {
  color: var(--color-text-muted);
  font-weight: 500;
  font-size: 15px;
}

/* 发表评论 */
.comment-editor {
  margin-bottom: 20px;
}

.comment-editor__actions {
  display: flex;
  justify-content: flex-end;
  margin-top: 10px;
}

/* 未登录引导条 */
.comment-login-tip {
  margin-bottom: 20px;
  padding: 12px 16px;
  border-radius: var(--radius-md);
  background: var(--color-primary-soft);
  color: var(--color-text-body);
  font-size: 13.5px;
}

/* 评论列表 */
.comment-list {
  display: flex;
  flex-direction: column;
}

.comment-item {
  display: flex;
  gap: 12px;
  padding: 14px 0;
  border-top: 1px solid var(--color-border-faint);
}

.comment-item:first-child {
  border-top: none;
}

/* 评论头像 */
.comment-item__avatar {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  flex-shrink: 0;
  border-radius: 50%;
  background: var(--color-primary-soft);
  color: var(--color-primary);
  font-size: 14px;
  font-weight: 600;
}

.comment-item__body {
  flex: 1;
  min-width: 0;
}

/* 评论头行：用户名 / 时间 + 删除 */
.comment-item__head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.comment-item__name {
  font-size: 14px;
  font-weight: 600;
  color: var(--color-text-title);
}

.comment-item__aside {
  display: flex;
  align-items: center;
  gap: 12px;
}

.comment-item__time {
  font-size: 12px;
  color: var(--color-text-muted);
}

.comment-item__delete {
  border: none;
  background: none;
  padding: 2px 6px;
  font-size: 12px;
  color: var(--color-text-muted);
  cursor: pointer;
  border-radius: 6px;
  transition: all var(--transition-base);
}

.comment-item__delete:hover {
  color: var(--color-danger);
  background: var(--color-danger-soft);
}

.comment-item__content {
  margin-top: 6px;
  font-size: 14px;
  line-height: 1.7;
  color: var(--color-text-body);
  word-break: break-word;
}

.comments__empty {
  margin-top: 8px;
}

/* 评论分页 */
.comments__pager {
  display: flex;
  justify-content: center;
  margin-top: 20px;
  padding-top: 16px;
  border-top: 1px solid var(--color-border-faint);
}

/* ---------- 响应式 ---------- */
@media (max-width: 768px) {
  .post-detail {
    padding: 20px;
  }

  .post-detail__title {
    font-size: 21px;
  }
}
</style>
