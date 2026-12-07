-- =============================================
-- ZGcampus 校园论坛系统 数据库初始化脚本
-- 数据库：zgcampus
-- =============================================

CREATE DATABASE IF NOT EXISTS zgcampus DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;

USE zgcampus;

-- ---------------------------------------------
-- 1. 用户表 user
-- ---------------------------------------------
CREATE TABLE IF NOT EXISTS `user` (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '用户ID',
    username    VARCHAR(50)  NOT NULL UNIQUE COMMENT '用户名',
    password    VARCHAR(255) NOT NULL COMMENT '密码（BCrypt加密）',
    avatar      VARCHAR(255) DEFAULT '' COMMENT '头像URL',
    gender      INT          DEFAULT 0 COMMENT '性别：0未知 1男 2女',
    role        VARCHAR(20)  DEFAULT 'USER' COMMENT '角色：USER普通用户 ADMIN管理员',
    create_time DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间'
) COMMENT '用户表';

-- ---------------------------------------------
-- 2. 分类表 category
-- ---------------------------------------------
CREATE TABLE IF NOT EXISTS category (
    id   BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '分类ID',
    name VARCHAR(50) NOT NULL COMMENT '分类名称'
) COMMENT '帖子分类表';

-- 初始化三个分类
INSERT INTO category (id, name) VALUES
    (1, '校园生活'),
    (2, '二手交易'),
    (3, '学习交流')
ON DUPLICATE KEY UPDATE name = VALUES(name);

-- ---------------------------------------------
-- 3. 帖子表 post
-- ---------------------------------------------
CREATE TABLE IF NOT EXISTS post (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '帖子ID',
    user_id     BIGINT       NOT NULL COMMENT '作者ID',
    category_id BIGINT       NOT NULL COMMENT '分类ID',
    title       VARCHAR(100) NOT NULL COMMENT '标题',
    content     TEXT         NOT NULL COMMENT '内容',
    images      VARCHAR(1000) DEFAULT '' COMMENT '配图URL，多张用英文逗号分隔',
    view_count  INT          DEFAULT 0 COMMENT '浏览数量',
    like_count  INT          DEFAULT 0 COMMENT '点赞数量',
    status      TINYINT      NOT NULL DEFAULT 0 COMMENT '审核状态：0正常 1待审核（举报达阈值，前台隐藏） 2已驳回',
    create_time DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '发布时间',
    update_time DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删除 1已删除',
    INDEX idx_category (category_id),
    INDEX idx_user (user_id),
    -- 列表页固定带 status = 0 过滤，配合该索引避免全表扫描
    INDEX idx_status (status)
) COMMENT '帖子表';

-- ---------------------------------------------
-- 4. 评论表 comment
-- ---------------------------------------------
CREATE TABLE IF NOT EXISTS comment (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '评论ID',
    user_id     BIGINT       NOT NULL COMMENT '评论者ID',
    post_id     BIGINT       NOT NULL COMMENT '帖子ID',
    content     VARCHAR(500) NOT NULL COMMENT '评论内容',
    create_time DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '评论时间',
    deleted     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删除 1已删除',
    INDEX idx_post (post_id)
) COMMENT '评论表';

-- ---------------------------------------------
-- 5. 点赞表 like_record
-- 注意：表名不要叫 like，因为 LIKE 是 SQL 关键字
-- 唯一索引 uk_user_post 保证一个用户只能点赞一次
-- ---------------------------------------------
CREATE TABLE IF NOT EXISTS like_record (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    user_id     BIGINT   NOT NULL COMMENT '用户ID',
    post_id     BIGINT   NOT NULL COMMENT '帖子ID',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '点赞时间',
    UNIQUE KEY uk_user_post (user_id, post_id)
) COMMENT '点赞记录表';

-- ---------------------------------------------
-- 6. 操作日志表 operation_log（敏感操作审计，由 OperationLogAspect 异步写入）
-- 注意：这张表原先只在 upgrade_v3_operation_log.sql 里，导致用 docker-compose
--      全新部署时只执行本文件，日志表不存在 → 写入失败。现统一并入 init.sql。
-- ---------------------------------------------
CREATE TABLE IF NOT EXISTS `operation_log`
(
    `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '日志ID',
    `user_id`     BIGINT       NULL COMMENT '操作人ID（未登录时为空）',
    `username`    VARCHAR(50)  NULL COMMENT '操作人用户名（冗余存一份，用户改名或注销后日志仍然可读）',
    `operation`   VARCHAR(100) NOT NULL COMMENT '操作描述，如"删除帖子"',
    `method`      VARCHAR(200) NOT NULL COMMENT '目标方法：类名.方法名',
    `params`      VARCHAR(2000) NULL COMMENT '请求参数（JSON，已脱敏、已截断）',
    `ip`          VARCHAR(50)  NULL COMMENT '客户端IP',
    `cost_time`   BIGINT       NULL COMMENT '耗时（毫秒）',
    `success`     TINYINT      NOT NULL DEFAULT 1 COMMENT '是否成功：1成功 0失败',
    `error_msg`   VARCHAR(500) NULL COMMENT '失败原因（成功时为空）',
    `create_time` DATETIME     NOT NULL COMMENT '操作时间',
    PRIMARY KEY (`id`),
    -- 联合索引：审计时最常见的查询是"某个人最近干了什么"
    KEY `idx_user_time` (`user_id`, `create_time`),
    -- 单列索引：按时间范围翻日志（如"查今天所有删除操作"）
    KEY `idx_create_time` (`create_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='操作日志（敏感操作审计）';

-- ---------------------------------------------
-- 7. 举报表 report（内容治理：用户举报 → 管理员审核）
-- 状态机：0待处理 → 1举报成立（帖子被删） / 2举报不成立（驳回举报）
-- ---------------------------------------------
CREATE TABLE IF NOT EXISTS `report`
(
    id            BIGINT      NOT NULL AUTO_INCREMENT COMMENT '举报ID',
    post_id       BIGINT      NOT NULL COMMENT '被举报的帖子ID',
    reporter_id   BIGINT      NOT NULL COMMENT '举报人ID',
    reason        VARCHAR(20) NOT NULL COMMENT '举报理由（枚举名）：SPAM/ABUSE/PORN/ILLEGAL/OTHER',
    detail        VARCHAR(200) DEFAULT '' COMMENT '补充说明（可选）',
    status        TINYINT     NOT NULL DEFAULT 0 COMMENT '处理状态：0待处理 1举报成立 2举报不成立',
    handler_id    BIGINT      NULL COMMENT '处理人ID（管理员）',
    handle_remark VARCHAR(200) DEFAULT '' COMMENT '处理备注',
    handle_time   DATETIME    NULL COMMENT '处理时间',
    create_time   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '举报时间',
    PRIMARY KEY (id),
    -- 一个用户对同一篇帖子只能举报一次（和 like_record 用唯一索引防重复是同一思路）
    UNIQUE KEY uk_reporter_post (reporter_id, post_id),
    -- 审核队列的典型查询：按状态筛 + 按时间排序
    KEY idx_status_time (status, create_time),
    KEY idx_post (post_id)
) COMMENT '举报记录表';

-- ---------------------------------------------
-- 默认管理员账号由应用启动时自动创建：admin / admin123
-- ---------------------------------------------
