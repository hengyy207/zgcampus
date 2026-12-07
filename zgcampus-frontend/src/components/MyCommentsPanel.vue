<template>
  <!-- 我的评论（个人中心 Tab 内容） -->
  <div class="my-comments">
    <div v-loading="loading" class="my-comments__list">
      <article v-for="comment in comments" :key="comment.id" class="my-comment">
        <p class="my-comment__content">{{ comment.content }}</p>
        <div class="my-comment__footer">
          <!-- 评论所属的帖子：点击可跳回去看上下文 -->
          <router-link class="my-comment__post" :to="`/post/${comment.postId}`">
            <Icon name="file" :size="13" />
            <span class="my-comment__post-title">{{ comment.postTitle }}</span>
          </router-link>
          <span class="meta-item">
            <Icon name="clock" :size="13" />
            {{ formatTime(comment.createTime) }}
          </span>
        </div>
      </article>
    </div>

    <el-empty
      v-if="!loading && comments.length === 0"
      description="还没有发表过评论"
      :image-size="72"
    />

    <!-- 分页 -->
    <div v-if="total > 0" class="my-comments__pager">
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
import { pageMyComments } from '../api/comment'
import { formatTime } from '../utils/format'
import Icon from './Icon.vue'

const comments = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(5)
const loading = ref(false)

// 加载我的评论
async function load() {
  loading.value = true
  try {
    const data = await pageMyComments({ page: page.value, size: size.value })
    comments.value = data.records
    total.value = data.total
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.my-comments__list {
  display: flex;
  flex-direction: column;
}

.my-comment {
  padding: 14px 12px;
  border-radius: var(--radius-md);
  transition: background var(--transition-base);
}

.my-comment:hover {
  background: var(--color-bg-soft);
}

.my-comment__content {
  font-size: 14.5px;
  line-height: 1.7;
  color: var(--color-text-title);
  word-break: break-word;
}

.my-comment__footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 10px;
}

/* 所属帖子链接 */
.my-comment__post {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  padding: 4px 10px;
  border-radius: var(--radius-pill);
  background: var(--color-primary-soft);
  color: var(--color-primary);
  font-size: 12.5px;
  transition: all var(--transition-base);
}

.my-comment__post:hover {
  background: var(--color-primary);
  color: #fff;
}

.my-comment__post-title {
  max-width: 240px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 分页 */
.my-comments__pager {
  display: flex;
  justify-content: center;
  margin-top: 16px;
}
</style>