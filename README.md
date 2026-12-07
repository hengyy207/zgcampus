# ZGcampus 校园论坛系统

面向校园用户的论坛应用。游客可以按分类或标题关键词查找帖子，注册用户可以发布图文帖、评论、点赞和举报。管理员可以处理举报、管理用户与帖子，并查看操作日志。

## 功能

| 场景 | 功能 |
| --- | --- |
| 浏览 | 帖子列表、分类筛选、标题搜索、帖子详情、评论分页和热榜 |
| 互动 | 注册登录、图文发帖、编辑与删除、评论、点赞和取消点赞 |
| 个人中心 | 修改个人资料、查看我的帖子和评论 |
| 内容治理 | 举报、待审核状态、管理员处理举报、违规下架和操作审计 |
| 用户管理 | 管理员查看和删除用户、强制指定用户下线 |

## 技术栈

- 后端使用 Java 17、Spring Boot 3、Spring Security、JWT、MyBatis-Plus、MySQL、Redis 和 Knife4j。
- 前端使用 Vue 3、Vite、Element Plus、Pinia、Vue Router 和 Axios。
- Docker Compose 可在本地启动 MySQL、Redis 和后端服务。

## 后端实现

- **认证与授权**。Spring Security 在每次请求中根据 JWT 建立认证。Redis Set 按用户保存 Token 的 `jti`，支持退出时撤销当前 Token、管理员撤销该用户的全部 Token，以及临近过期时续期。管理员接口按角色校验，编辑和删除帖子还会校验作者归属。
- **帖子详情缓存**。使用缓存旁路模式，空值标记用于缓解缓存穿透，互斥锁用于控制热点缓存重建，随机 TTL 用于分散过期时间。缓存命中时仍从数据库刷新审核状态和计数基数。
- **点赞、热榜与浏览量**。Redis Set 保存点赞用户，ZSet 维护热榜，Hash 聚合浏览增量。定时任务通过 `RENAME` 换出一批增量，用 `CASE WHEN` 批量写回 MySQL。回填异常时会尝试把增量合并回待处理 Hash。
- **限流与审计**。自定义注解和 Spring AOP 接入限流，Redis ZSet 与 Lua 实现滑动窗口，支持用户与 IP 两个维度。操作日志在脱敏后通过异步线程池写入数据库。
- **举报与审核**。同一用户对同一帖子只能举报一次，待处理举报达到阈值后帖子进入待审核。管理员可确认违规并下架，或驳回举报。审核阈值通过 `REPORT_THRESHOLD` 配置，默认值为 5。

## 本地运行

需要 JDK 17、Maven 3.8+、MySQL 8.0、Redis 6.0+ 和 Node.js 18+。以下命令以 Windows PowerShell 为例。

### 1. 初始化 MySQL 和 Redis

启动 MySQL 与 Redis。在 MySQL 客户端执行 [init.sql](zgcampus-backend/sql/init.sql)，脚本会创建 `zgcampus` 数据库、业务表和初始分类。已有旧版数据库时，按实际版本查看 [SQL 目录](zgcampus-backend/sql/)中的增量脚本。

### 2. 填写本地配置

从项目根目录复制环境变量模板。

```powershell
Copy-Item .env.example .env
```

在 `.env` 中填写本地 MySQL、Redis 的连接信息和 `JWT_SECRET`。数据库名使用 `zgcampus`，Redis 无密码时将 `REDIS_PASSWORD` 留空。JWT 密钥至少 32 字节。`.env` 用于保存本地配置，仓库提供 [环境变量模板](.env.example)。

### 3. 启动后端

在项目根目录执行以下命令，等待后端启动完成。

```powershell
Set-Location zgcampus-backend
mvn spring-boot:run
```

接口文档见 [Knife4j](http://localhost:8080/doc.html)。无 `admin` 用户时，后端会初始化本地演示账号，用户名 `admin`，密码 `admin123`。这组凭证仅用于本地演示。

### 4. 启动前端

另开一个终端，从项目根目录执行以下命令。

```powershell
Set-Location zgcampus-frontend
npm ci
npm run dev
```

打开 [论坛首页](http://localhost:5173)。可以注册账号、发布帖子，再从首页打开详情并体验评论和点赞。

当前 [Vite 开发代理](zgcampus-frontend/vite.config.js)缺少 `/report` 路由。本地验证提交举报时，可在 Knife4j 中携带登录 Token 调用后端 `POST /report`。

## 使用 Docker Compose 启动后端

先按本地运行步骤准备根目录 `.env`，设置 MySQL 和 Redis 密码及 JWT 密钥。使用 Compose 初始化数据库时，`DB_NAME` 保持为 `zgcampus`，`DB_USERNAME` 使用 `root`。

从项目根目录执行以下命令。Docker 镜像使用 Maven 预先打包的 JAR。

```powershell
Set-Location zgcampus-backend
mvn package -DskipTests
Set-Location ..
docker compose up -d --build
docker compose ps
```

Compose 启动 MySQL、Redis 和后端，前端按上面的步骤用 Vite 单独启动。MySQL 的初始化脚本在首次创建数据卷时运行。

## 测试与构建

从项目根目录执行对应命令。

```powershell
mvn -f zgcampus-backend/pom.xml test
npm --prefix zgcampus-frontend run build
```

执行前端构建前，先在前端目录运行 `npm ci`。

## 目录结构

```text
├── zgcampus-backend/    Spring Boot 后端、测试和 SQL 脚本
├── zgcampus-frontend/   Vue 页面、路由和 API 封装
├── .env.example        本地配置模板
└── docker-compose.yml  MySQL、Redis 和后端容器配置
```
