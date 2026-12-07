<template>
  <!-- 首页：帖子列表 -->
  <div class="page-container">
    <!-- 排序方式切换：最新发布 / 热度排行 -->
    <div class="mode-bar">
      <div class="mode-switch" role="tablist" aria-label="排序方式">
        <button
          class="mode-switch__item"
          :class="{ 'mode-switch__item--active': mode === 'latest' }"
          role="tab"
          :aria-selected="mode === 'latest'"
          @click="switchMode('latest')"
        >
          最新发布
        </button>
        <button
          class="mode-switch__item"
          :class="{ 'mode-switch__item--active': mode === 'hot' }"
          role="tab"
          :aria-selected="mode === 'hot'"
          @click="switchMode('hot')"
        >
          <Icon name="flame" :size="15" />
          热度排行
        </button>
      </div>
      <span v-if="mode === 'hot'" class="mode-bar__tip">
        按「点赞 ×3 + 浏览 ×1」计算热度，取前 20 篇
      </span>
    </div>

    <!-- 筛选与搜索区（仅最新模式：热榜是全站榜单，不支持分类/搜索过滤） -->
    <div v-if="mode === 'latest'" class="filter-bar">
      <!-- 分类胶囊标签 -->
      <div class="filter-pills" role="tablist" aria-label="帖子分类">
        <button
          class="pill"
          :class="{ 'pill--active': activeCategory === null }"
          role="tab"
          :aria-selected="activeCategory === null"
          @click="handleCategoryChange(null)"
        >
          全部
        </button>
        <button
          v-for="cat in categories"
          :key="cat.id"
          class="pill"
          :class="{ 'pill--active': activeCategory === cat.id }"
          role="tab"
          :aria-selected="activeCategory === cat.id"
          @click="handleCategoryChange(cat.id)"
        >
          {{ cat.name }}
        </button>
      </div>

      <!-- 搜索框 -->
      <el-input
        v-model="keyword"
        class="search-input"
        placeholder="搜索帖子标题…"
        clearable
        @keyup.enter="handleSearch"
        @clear="handleSearch"
      >
        <template #prefix>
          <Icon name="search" :size="15" />
        </template>
      </el-input>
    </div>

    <!-- 帖子卡片列表 -->
    <div class="post-list" v-loading="loading || hotLoading">
      <article
        v-for="(post, index) in displayPosts"
        :key="post.id"
        class="post-card"
        role="link"
        tabindex="0"
        @click="goDetail(post.id)"
        @keyup.enter="goDetail(post.id)"
      >
        <!-- 标题（+ 热榜名次）+ 分类徽章 -->
        <div class="post-card__head">
          <div class="post-card__title-wrap">
            <span
              v-if="mode === 'hot'"
              class="rank-badge"
              :class="rankClass(index)"
            >{{ index + 1 }}</span>
            <h3 class="post-card__title">{{ post.title }}</h3>
          </div>
          <span class="badge" :class="badgeClassOf(post.category)">{{ post.category }}</span>
        </div>

        <!-- 摘要：两行截断 -->
        <p class="post-card__summary">{{ post.summary }}</p>

        <!-- 底部元数据：左 作者/时间，右 点赞/浏览 -->
        <div class="post-card__footer">
          <div class="post-card__meta">
            <span class="meta-item">
              <Icon name="user" :size="14" />
              {{ post.author }}
            </span>
            <span class="meta-item">
              <Icon name="clock" :size="14" />
              {{ formatTime(post.createTime) }}
            </span>
          </div>
          <div class="post-card__stats">
            <span class="meta-item">
              <Icon name="like" :size="14" />
              {{ post.likeCount }}
            </span>
            <span class="meta-item">
              <Icon name="eye" :size="14" />
              {{ post.viewCount }}
            </span>
          </div>
        </div>
      </article>
    </div>

    <!-- 空状态 -->
    <div v-if="!loading && !hotLoading && displayPosts.length === 0" class="empty-state">
      <el-empty :description="mode === 'hot' ? '还没有热度数据，快去逛逛吧' : '暂无帖子'">
        <el-button v-if="mode === 'latest'" type="primary" @click="router.push('/post-create')">
          <Icon name="edit" :size="15" />
          发布第一篇帖子
        </el-button>
      </el-empty>
    </div>

    <!-- 分页（仅最新模式，热榜固定取前 20 篇） -->
    <div v-if="mode === 'latest' && total > 0" class="pager">
      <span class="pager__total">共 {{ total }} 条</span>
      <el-pagination
        v-model:current-page="page"
        :page-size="size"
        :total="total"
        layout="prev, pager, next"
        @current-change="loadPosts"
      />
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { pagePosts, getHotPosts } from '../api/post'
import { listCategories } from '../api/category'
import { formatTime, badgeClassOf } from '../utils/format'
import Icon from '../components/Icon.vue'

const router = useRouter()

// 排序模式：latest 最新发布 / hot 热度排行
const mode = ref('latest')

// 最新模式的列表数据
const posts = ref([])
const categories = ref([])
const total = ref(0)
const page = ref(1)
const size = 10
const activeCategory = ref(null)
const keyword = ref('')
const loading = ref(false)

// 热榜数据
const hotPosts = ref([])
const hotLoading = ref(false)

// 当前要展示的列表：两种模式共用一个渲染模板
const displayPosts = computed(() => (mode.value === 'hot' ? hotPosts.value : posts.value))

// 加载帖子列表（最新模式）
async function loadPosts() {
  loading.value = true
  try {
    const data = await pagePosts({
      page: page.value,
      size,
      categoryId: activeCategory.value || undefined,
      keyword: keyword.value || undefined
    })
    posts.value = data.records
    total.value = data.total
  } finally {
    loading.value = false
  }
}

// 加载热榜
async function loadHot() {
  hotLoading.value = true
  try {
    hotPosts.value = await getHotPosts(20)
  } finally {
    hotLoading.value = false
  }
}

// 切换排序模式
function switchMode(target) {
  if (mode.value === target) return
  mode.value = target
  if (target === 'hot') {
    loadHot()
  } else {
    // 切回最新时重新拉一次，避免看到离开时的旧数据
    loadPosts()
  }
}

// 名次配色：前三名高亮
function rankClass(index) {
  return `rank-badge--top${index + 1}`
}

// 加载分类
async function loadCategories() {
  categories.value = await listCategories()
}

// 切换分类：回到第一页重新加载
function handleCategoryChange(catId) {
  activeCategory.value = catId
  page.value = 1
  loadPosts()
}

// 搜索
function handleSearch() {
  page.value = 1
  loadPosts()
}

// 进入帖子详情
function goDetail(id) {
  router.push(`/post/${id}`)
}

onMounted(() => {
  loadCategories()
  loadPosts()
})
</script>

<style scoped>
/* ---------- 排序方式切换 ---------- */
.mode-bar {
  display: flex;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
  margin-bottom: 18px;
}

.mode-switch {
  display: inline-flex;
  gap: 4px;
  padding: 4px;
  border-radius: var(--radius-pill);
  background: var(--color-bg-soft);
}

.mode-switch__item {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 7px 18px;
  border: none;
  border-radius: var(--radius-pill);
  background: transparent;
  color: var(--color-text-body);
  font-size: 13.5px;
  font-weight: 500;
  cursor: pointer;
  transition: all var(--transition-base);
}

.mode-switch__item:hover {
  color: var(--color-primary);
}

.mode-switch__item--active {
  background: var(--color-bg-surface);
  color: var(--color-primary);
  box-shadow: var(--shadow-xs);
}

.mode-bar__tip {
  font-size: 12.5px;
  color: var(--color-text-muted);
}

/* ---------- 筛选与搜索区 ---------- */
.filter-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 14px;
  margin-bottom: 22px;
}

/* 分类胶囊标签 */
.filter-pills {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.pill {
  padding: 8px 18px;
  border: none;
  border-radius: var(--radius-pill);
  background: var(--color-bg-surface);
  color: var(--color-text-body);
  font-size: 13.5px;
  font-weight: 500;
  cursor: pointer;
  box-shadow: var(--shadow-xs), 0 0 0 1px rgba(31, 45, 61, 0.03);
  transition: all var(--transition-base);
}

.pill:hover {
  color: var(--color-primary);
  background: var(--color-primary-soft);
}

/* 选中态：明显主色背景 */
.pill--active {
  background: var(--color-primary);
  color: #fff;
  box-shadow: var(--shadow-primary);
}

.pill--active:hover {
  background: var(--color-primary-hover);
  color: #fff;
}

/* 搜索框：胶囊圆角 */
.search-input {
  width: 260px;
}

.search-input :deep(.el-input__wrapper) {
  border-radius: var(--radius-pill);
  padding-left: 14px;
}

@media (max-width: 768px) {
  .search-input {
    width: 100%;
  }
}

/* ---------- 帖子列表 ---------- */
.post-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

/* 帖子卡片：柔和阴影 + 大圆角 + hover 上浮 */
.post-card {
  background: var(--color-bg-surface);
  border-radius: var(--radius-lg);
  padding: 22px 24px;
  cursor: pointer;
  box-shadow: var(--shadow-xs), 0 0 0 1px rgba(31, 45, 61, 0.03);
  transition: transform var(--transition-base), box-shadow var(--transition-base);
}

.post-card:hover {
  transform: translateY(-3px);
  box-shadow: var(--shadow-md), 0 0 0 1px rgba(31, 45, 61, 0.03);
}

.post-card:hover .post-card__title {
  color: var(--color-primary);
}

/* 标题行：标题 + 分类徽章两端对齐 */
.post-card__head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
}

/* 标题与名次排在一起 */
.post-card__title-wrap {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.post-card__title {
  font-size: 18px;
  font-weight: 600;
  color: var(--color-text-title);
  transition: color var(--transition-base);
}

/* 热榜名次徽章 */
.rank-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  flex-shrink: 0;
  border-radius: 8px;
  background: var(--color-bg-soft);
  color: var(--color-text-muted);
  font-size: 13px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

.rank-badge--top1 {
  background: #fff1e5;
  color: #e8590c;
}

.rank-badge--top2 {
  background: var(--color-primary-soft);
  color: var(--color-primary);
}

.rank-badge--top3 {
  background: #eefaf3;
  color: #0ca678;
}

/* 摘要：两行截断省略 */
.post-card__summary {
  margin: 8px 0 14px;
  font-size: 14px;
  color: var(--color-text-body);
  line-height: 1.7;
  display: -webkit-box;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
  overflow: hidden;
}

/* 底部元数据：左 作者/时间，右 点赞/浏览 */
.post-card__footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  padding-top: 12px;
  border-top: 1px solid var(--color-border-faint);
}

.post-card__meta,
.post-card__stats {
  display: flex;
  align-items: center;
  gap: 16px;
}

/* ---------- 分页区 ---------- */
.pager {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 16px;
  margin-top: 28px;
}

.pager__total {
  font-size: 13px;
  color: var(--color-text-muted);
}

/* ---------- 空状态 ---------- */
.empty-state {
  padding: 32px 0;
}

/* ---------- 响应式 ---------- */
@media (max-width: 768px) {
  .post-card {
    padding: 18px;
  }

  .post-card__title {
    font-size: 16.5px;
  }

  .post-card__meta,
  .post-card__stats {
    gap: 10px;
  }
}
</style>