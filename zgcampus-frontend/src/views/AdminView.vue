<template>
  <!-- 后台管理页（仅管理员） -->
  <div class="page-container">
    <div class="page-header">
      <h1 class="page-header__title">后台管理</h1>
      <p class="page-header__subtitle">管理论坛用户与帖子内容</p>
    </div>

    <section class="app-card admin-card">
      <!-- 用户管理 / 帖子管理 两个标签页 -->
      <el-tabs v-model="activeTab">
        <!-- ============ 用户管理 ============ -->
        <el-tab-pane label="用户管理" name="users">
          <div class="admin-toolbar">
            <el-input
              v-model="userKeyword"
              class="admin-toolbar__search"
              placeholder="按用户名搜索"
              clearable
              @keyup.enter="handleSearchUsers"
              @clear="handleSearchUsers"
            >
              <template #prefix>
                <Icon name="search" :size="15" />
              </template>
            </el-input>
          </div>

          <el-table :data="users" class="admin-table">
            <el-table-column prop="id" label="ID" width="80" />
            <el-table-column prop="username" label="用户名" min-width="140" />
            <el-table-column label="角色" width="120">
              <template #default="{ row }">
                <span class="badge" :class="row.role === 'ADMIN' ? 'badge--admin' : 'badge--user'">
                  {{ row.role === 'ADMIN' ? '管理员' : '普通用户' }}
                </span>
              </template>
            </el-table-column>
            <el-table-column label="注册时间" width="180">
              <template #default="{ row }">
                <span class="table-time">{{ formatTime(row.createTime) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="170" align="center">
              <template #default="{ row }">
                <!-- 踢下线：删除该用户在 Redis 白名单里的全部 jti，所有设备立即失效 -->
                <el-button
                  type="warning"
                  text
                  size="small"
                  :disabled="row.role === 'ADMIN'"
                  @click="handleKickUser(row)"
                >
                  踢下线
                </el-button>
                <el-button
                  type="danger"
                  text
                  size="small"
                  :disabled="row.role === 'ADMIN'"
                  @click="handleDeleteUser(row)"
                >
                  删除
                </el-button>
              </template>
            </el-table-column>
          </el-table>

          <div class="admin-pager">
            <el-pagination
              v-model:current-page="userPage"
              :page-size="10"
              :total="userTotal"
              layout="prev, pager, next"
              @current-change="loadUsers"
            />
          </div>
        </el-tab-pane>

        <!-- ============ 帖子管理 ============ -->
        <el-tab-pane label="帖子管理" name="posts">
          <div class="admin-toolbar">
            <el-button size="small" :loading="flushing" @click="handleFlushViewCount">
              手动回填浏览量
            </el-button>
            <span class="admin-toolbar__hint">
              浏览量先累加在 Redis（避免高频 UPDATE 抢同一行的写锁），由定时任务每 5 分钟批量写回；
              这里可以立即触发一次，便于验证效果。
            </span>
          </div>

          <el-table :data="posts" class="admin-table">
            <el-table-column prop="id" label="ID" width="80" />
            <el-table-column prop="title" label="标题" min-width="200" show-overflow-tooltip />
            <el-table-column prop="author" label="作者" width="120" />
            <el-table-column label="分类" width="120">
              <template #default="{ row }">
                <span class="badge" :class="badgeClassOf(row.category)">{{ row.category }}</span>
              </template>
            </el-table-column>
            <el-table-column label="发布时间" width="180">
              <template #default="{ row }">
                <span class="table-time">{{ formatTime(row.createTime) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="100" align="center">
              <template #default="{ row }">
                <el-button type="danger" text size="small" @click="handleDeletePost(row)">
                  删除
                </el-button>
              </template>
            </el-table-column>
          </el-table>

          <div class="admin-pager">
            <el-pagination
              v-model:current-page="postPage"
              :page-size="10"
              :total="postTotal"
              layout="prev, pager, next"
              @current-change="loadPosts"
            />
          </div>
        </el-tab-pane>
        <!-- ============ 内容审核（举报队列） ============ -->
        <el-tab-pane label="内容审核" name="moderation">
          <div class="admin-toolbar">
            <el-radio-group v-model="reportStatusFilter" size="small" @change="handleFilterReports">
              <el-radio-button value="">全部</el-radio-button>
              <el-radio-button :value="0">待处理</el-radio-button>
              <el-radio-button :value="1">举报成立</el-radio-button>
              <el-radio-button :value="2">举报不成立</el-radio-button>
            </el-radio-group>
            <span class="admin-toolbar__hint">
              待处理举报数达到阈值时，帖子会自动转入「待审核」并对普通用户隐藏；
              判定成立即下架（逻辑删除），驳回则恢复展示。
            </span>
          </div>

          <el-table v-loading="reportLoading" :data="reports" class="admin-table">
            <el-table-column label="举报时间" width="170">
              <template #default="{ row }">
                <span class="table-time">{{ formatTime(row.createTime) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="被举报帖子" min-width="200">
              <template #default="{ row }">
                <a
                  v-if="row.postTitle !== '帖子已删除'"
                  :href="`/post/${row.postId}`"
                  target="_blank"
                  class="admin-link"
                >
                  {{ row.postTitle }}
                </a>
                <span v-else class="table-time">帖子已删除</span>
                <span v-if="row.postStatus === 1" class="badge badge--admin audit-badge">审核中</span>
              </template>
            </el-table-column>
            <el-table-column prop="postAuthor" label="作者" width="110" />
            <el-table-column prop="reporterName" label="举报人" width="110" />
            <el-table-column label="理由" width="130">
              <template #default="{ row }">
                <span class="badge badge--default">{{ row.reasonLabel }}</span>
              </template>
            </el-table-column>
            <el-table-column label="补充说明" min-width="160" show-overflow-tooltip>
              <template #default="{ row }">
                <span class="table-time">{{ row.detail || '—' }}</span>
              </template>
            </el-table-column>
            <el-table-column label="处理结果" width="150">
              <template #default="{ row }">
                <el-tag
                  :type="row.status === 0 ? 'warning' : row.status === 1 ? 'danger' : 'info'"
                  size="small"
                  effect="light"
                >
                  {{ row.statusLabel }}
                </el-tag>
                <div v-if="row.handlerName" class="table-time">
                  {{ row.handlerName }} · {{ formatTime(row.handleTime) }}
                </div>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="150" align="center">
              <template #default="{ row }">
                <template v-if="row.status === 0">
                  <el-button type="danger" text size="small" @click="handleReportAction(row, 'CONFIRM')">
                    判定违规
                  </el-button>
                  <el-button type="primary" text size="small" @click="handleReportAction(row, 'REJECT')">
                    驳回
                  </el-button>
                </template>
                <span v-else class="table-time">已处理</span>
              </template>
            </el-table-column>
          </el-table>

          <div class="admin-pager">
            <el-pagination
              v-model:current-page="reportPage"
              :page-size="10"
              :total="reportTotal"
              layout="prev, pager, next"
              @current-change="loadReports"
            />
          </div>
        </el-tab-pane>

        <!-- ============ 操作日志（审计） ============ -->
        <el-tab-pane label="操作日志" name="logs">
          <div class="admin-toolbar">
            <el-button size="small" :loading="logLoading" @click="loadLogs">刷新</el-button>
            <span class="admin-toolbar__hint">
              敏感操作（删除帖子 / 删除用户 / 踢人下线）由 AOP 切面异步记录，成功和失败都留痕，
              参数中的 password / token / secret 已脱敏。
            </span>
          </div>

          <el-table v-loading="logLoading" :data="logs" class="admin-table">
            <el-table-column label="时间" width="170">
              <template #default="{ row }">
                <span class="table-time">{{ formatTime(row.createTime) }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="username" label="操作人" width="120" />
            <el-table-column prop="operation" label="操作" width="150" show-overflow-tooltip />
            <el-table-column prop="ip" label="IP" width="130" />
            <el-table-column label="耗时" width="90">
              <template #default="{ row }">
                <span class="table-time">{{ row.costTime }} ms</span>
              </template>
            </el-table-column>
            <el-table-column label="结果" width="90">
              <template #default="{ row }">
                <el-tag :type="row.success ? 'success' : 'danger'" size="small" effect="light">
                  {{ row.success ? '成功' : '失败' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="失败原因 / 请求参数" min-width="280" show-overflow-tooltip>
              <template #default="{ row }">
                <span class="table-time">{{ row.errorMsg || row.params || '-' }}</span>
              </template>
            </el-table-column>
          </el-table>

          <div class="admin-pager">
            <el-pagination
              v-model:current-page="logPage"
              :page-size="10"
              :total="logTotal"
              layout="prev, pager, next"
              @current-change="loadLogs"
            />
          </div>
        </el-tab-pane>
      </el-tabs>
    </section>
  </div>
</template>

<script setup>
import { ref, onMounted, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  pageUsers,
  deleteUser,
  pageAllPosts,
  deletePostByAdmin,
  pageLogs,
  kickUser,
  flushViewCount,
  pageReports,
  handleReport
} from '../api/admin'
import { formatTime, badgeClassOf } from '../utils/format'
import Icon from '../components/Icon.vue'

const activeTab = ref('users')

// 用户管理数据
const users = ref([])
const userTotal = ref(0)
const userPage = ref(1)
const userKeyword = ref('')

// 帖子管理数据
const posts = ref([])
const postTotal = ref(0)
const postPage = ref(1)
const flushing = ref(false)

// 操作日志数据
const logs = ref([])
const logTotal = ref(0)
const logPage = ref(1)
const logLoading = ref(false)

// 内容审核数据
const reports = ref([])
const reportTotal = ref(0)
const reportPage = ref(1)
const reportLoading = ref(false)
// '' 表示不过滤（全部）；0/1/2 对应后端 report.status
const reportStatusFilter = ref('')

// 加载用户列表
async function loadUsers() {
  const data = await pageUsers({ page: userPage.value, size: 10, username: userKeyword.value || undefined })
  users.value = data.records
  userTotal.value = data.total
}

// 加载帖子列表
async function loadPosts() {
  const data = await pageAllPosts({ page: postPage.value, size: 10 })
  posts.value = data.records
  postTotal.value = data.total
}

// 加载操作日志
async function loadLogs() {
  logLoading.value = true
  try {
    const data = await pageLogs({ page: logPage.value, size: 10 })
    logs.value = data.records
    logTotal.value = data.total
  } finally {
    logLoading.value = false
  }
}

// 搜索用户：回到第一页
function handleSearchUsers() {
  userPage.value = 1
  loadUsers()
}

// 踢下线：作废该用户在所有设备上的 Token
async function handleKickUser(row) {
  await ElMessageBox.confirm(
    `确定让用户「${row.username}」下线吗？该用户所有设备的登录状态都会立即失效。`,
    '提示',
    { type: 'warning' }
  )
  const sessions = await kickUser(row.id)
  ElMessage.success(sessions > 0 ? `已踢下线，作废 ${sessions} 个会话` : '该用户当前没有有效会话')
}

// 手动触发浏览量回填（Redis 缓冲 → MySQL）
async function handleFlushViewCount() {
  flushing.value = true
  try {
    const count = await flushViewCount()
    ElMessage.success(count > 0 ? `已回填 ${count} 篇帖子的浏览量` : '当前没有待回填的浏览量')
  } finally {
    flushing.value = false
  }
}

// 加载举报队列
async function loadReports() {
  reportLoading.value = true
  try {
    const data = await pageReports({
      page: reportPage.value,
      size: 10,
      // '' 是前端"全部"的哨兵值，不能直接发给后端（会被当成字符串 "true/false" 之类解析）
      status: reportStatusFilter.value === '' ? undefined : reportStatusFilter.value
    })
    reports.value = data.records
    reportTotal.value = data.total
  } finally {
    reportLoading.value = false
  }
}

// 切换筛选条件：回到第一页，否则可能停在一个不存在的页码上
function handleFilterReports() {
  reportPage.value = 1
  loadReports()
}

/**
 * 处理举报
 * CONFIRM：举报成立 → 帖子按违规下架（逻辑删除），同帖其余待处理举报一并结案
 * REJECT ：举报不成立 → 驳回，若该帖已无待处理举报则恢复正常展示
 */
async function handleReportAction(row, result) {
  const isConfirm = result === 'CONFIRM'
  const message = isConfirm
    ? `确认「${row.postTitle}」内容违规？帖子将被下架，且不可从前台恢复。`
    : `确认驳回这条举报？若该帖子已无其他待处理举报，将恢复正常展示。`
  // 用 prompt 而不是 confirm：处理备注是审计的一部分，顺手就能填
  const { value } = await ElMessageBox.prompt(message, isConfirm ? '判定违规' : '驳回举报', {
    confirmButtonText: '确认',
    cancelButtonText: '取消',
    inputType: 'textarea',
    inputPlaceholder: '处理备注（选填，会记录在该举报上）',
    inputValidator: () => true,
    type: isConfirm ? 'warning' : 'info'
  })
  await handleReport(row.id, { result, remark: value?.trim() || undefined })
  ElMessage.success(isConfirm ? '已判定违规，帖子已下架' : '已驳回该举报')
  await loadReports()
}

// 删除用户
async function handleDeleteUser(row) {
  await ElMessageBox.confirm(`确定删除用户「${row.username}」吗？其帖子、评论将一并删除！`, '警告', { type: 'warning' })
  await deleteUser(row.id)
  ElMessage.success('删除成功')
  await loadUsers()
}

// 删除帖子
async function handleDeletePost(row) {
  await ElMessageBox.confirm(`确定删除帖子「${row.title}」吗？`, '警告', { type: 'warning' })
  await deletePostByAdmin(row.id)
  ElMessage.success('删除成功')
  await loadPosts()
}

// 切换标签页时加载对应数据
watch(activeTab, (tab) => {
  if (tab === 'users') loadUsers()
  else if (tab === 'posts') loadPosts()
  else if (tab === 'moderation') loadReports()
  else loadLogs()
})

onMounted(loadUsers)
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

/* 工具栏 */
.admin-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 16px;
}

/* 工具栏右侧说明文字 */
.admin-toolbar__hint {
  font-size: 12.5px;
  color: var(--color-text-muted);
  line-height: 1.6;
}

.admin-toolbar__search {
  width: 240px;
}

.admin-toolbar__search :deep(.el-input__wrapper) {
  border-radius: var(--radius-pill);
}

/* 表格容器：圆角裁切 */
.admin-table {
  width: 100%;
  border-radius: var(--radius-md);
  overflow: hidden;
}

/* 表格内的链接（跳转帖子详情） */
.admin-link {
  color: var(--color-primary);
  text-decoration: none;
}

.admin-link:hover {
  text-decoration: underline;
}

/* "审核中"小徽章：紧跟标题，不换行 */
.audit-badge {
  margin-left: 6px;
  vertical-align: middle;
}

.table-time {
  font-size: 13px;
  color: var(--color-text-muted);
  font-variant-numeric: tabular-nums;
}

/* 分页 */
.admin-pager {
  display: flex;
  justify-content: center;
  margin-top: 18px;
}

@media (max-width: 768px) {
  .admin-toolbar__search {
    width: 100%;
  }
}
</style>
