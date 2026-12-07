<template>
  <!-- 我的帖子（个人中心 Tab 内容） -->
  <div class="my-posts">
    <!-- 工具栏：分类筛选 + 标题搜索（后端 /post/my 支持这两个条件） -->
    <div class="my-posts__toolbar">
      <el-select
        v-model="categoryId"
        placeholder="全部分类"
        clearable
        class="my-posts__select"
        @change="handleSearch"
      >
        <el-option v-for="cat in categories" :key="cat.id" :label="cat.name" :value="cat.id" />
      </el-select>

      <el-input
        v-model="keyword"
        class="my-posts__search"
        placeholder="搜索我的帖子标题…"
        clearable
        @keyup.enter="handleSearch"
        @clear="handleSearch"
      >
        <template #prefix>
          <Icon name="search" :size="15" />
        </template>
      </el-input>
    </div>

    <!-- 列表 -->
    <div v-loading="loading" class="my-posts__list">
      <article v-for="post in posts" :key="post.id" class="my-post" @click="goDetail(post.id)">
        <div class="my-post__main">
          <h4 class="my-post__title">
            {{ post.title }}
            <!-- 被举报转入待审核时给作者一个明确提示，
                 否则作者会以为自己的帖子"凭空消失了" -->
            <span v-if="post.status === 1" class="my-post__audit">审核中</span>
          </h4>
          <div class="my-post__meta">
            <span class="badge" :class="badgeClassOf(post.category)">{{ post.category }}</span>
            <span class="meta-item">
              <Icon name="clock" :size="13" />
              {{ formatTime(post.createTime) }}
            </span>
            <span class="meta-item">
              <Icon name="like" :size="13" />
              {{ post.likeCount }}
            </span>
            <span class="meta-item">
              <Icon name="eye" :size="13" />
              {{ post.viewCount }}
            </span>
          </div>
        </div>

        <!-- 操作按钮：@click.stop 防止冒泡触发整行跳转 -->
        <div class="my-post__actions" @click.stop>
          <el-button text size="small" @click="goEdit(post.id)">编辑</el-button>
          <el-button text type="danger" size="small" @click="handleDelete(post)">删除</el-button>
        </div>
      </article>
    </div>

    <el-empty
      v-if="!loading && posts.length === 0"
      description="还没有发布过帖子"
      :image-size="72"
    />

    <!-- 分页 -->
    <div v-if="total > 0" class="my-posts__pager">
      <el-pagination
        v-model:current-page="page"
        :page-size="size"
        :total="total"
        layout="prev, pager, next"
        @current-change="load"
      />
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { pageMyPosts, deletePost } from '../api/post'
import { listCategories } from '../api/category'
import { formatTime, badgeClassOf } from '../utils/format'
import Icon from './Icon.vue'

const router = useRouter()

const posts = ref([])
const categories = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(5)
const loading = ref(false)

// 筛选条件
const categoryId = ref(null)
const keyword = ref('')

// 加载我的帖子
async function load() {
  loading.value = true
  try {
    const data = await pageMyPosts({
      page: page.value,
      size: size.value,
      categoryId: categoryId.value || undefined,
      keyword: keyword.value || undefined
    })
    posts.value = data.records
    total.value = data.total
  } finally {
    loading.value = false
  }
}

// 筛选变化：回到第一页重新查
function handleSearch() {
  page.value = 1
  load()
}

function goDetail(id) {
  router.push(`/post/${id}`)
}

function goEdit(id) {
  router.push(`/post/${id}/edit`)
}

// 删除自己的帖子
async function handleDelete(post) {
  await ElMessageBox.confirm(`确定删除「${post.title}」吗？`, '提示', { type: 'warning' })
  await deletePost(post.id)
  ElMessage.success('删除成功')
  // 删掉当前页最后一条时往前退一页，避免停在空页
  if (posts.value.length === 1 && page.value > 1) {
    page.value -= 1
  }
  await load()
}

onMounted(async () => {
  categories.value = await listCategories()
  await load()
})
</script>

<style scoped>
/* 工具栏 */
.my-posts__toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 14px;
}

.my-posts__select {
  width: 160px;
}

.my-posts__search {
  width: 240px;
}

/* 列表 */
.my-posts__list {
  display: flex;
  flex-direction: column;
}

.my-post {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 14px 12px;
  border-radius: var(--radius-md);
  cursor: pointer;
  transition: background var(--transition-base);
}

.my-post:hover {
  background: var(--color-bg-soft);
}

.my-post__main {
  min-width: 0;
  flex: 1;
}

.my-post__title {
  font-size: 15px;
  font-weight: 600;
  color: var(--color-text-title);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.my-post:hover .my-post__title {
  color: var(--color-primary);
}

/* "审核中"标记：贴在标题末尾，字号和颜色都弱于标题本身 */
.my-post__audit {
  display: inline-block;
  margin-left: 6px;
  padding: 1px 6px;
  border-radius: var(--radius-pill);
  font-size: 11px;
  font-weight: 500;
  vertical-align: 1px;
  color: var(--el-color-warning, #ea8509);
  background: var(--el-color-warning-light-9, #fdf6ec);
}

.my-post__meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 8px;
}

.my-post__actions {
  display: flex;
  align-items: center;
  gap: 2px;
  flex-shrink: 0;
}

/* 分页 */
.my-posts__pager {
  display: flex;
  justify-content: center;
  margin-top: 16px;
}

@media (max-width: 768px) {
  .my-posts__select,
  .my-posts__search {
    width: 100%;
  }

  .my-post {
    align-items: flex-start;
  }
}
</style>