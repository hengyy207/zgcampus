-- ============================================================
-- v4：内容治理（举报 + 审核状态机）
--
-- 适用：已经跑过 init.sql 的老库，补字段和表。
-- 执行：mysql -u root -p zgcampus < upgrade_v4_moderation.sql
--
-- MySQL 8 的 ALTER TABLE 不支持 ADD COLUMN IF NOT EXISTS，
-- 所以这里先用 information_schema 判断再决定是否执行，
-- 保证脚本可以重复执行（幂等）—— 不然第二次执行就报 1060 字段重复。
-- ============================================================

USE zgcampus;

-- ---------- 1. post.status：审核状态 ----------
SET @col_exists := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'zgcampus' AND TABLE_NAME = 'post' AND COLUMN_NAME = 'status'
);
SET @ddl := IF(@col_exists = 0,
    'ALTER TABLE post ADD COLUMN status TINYINT NOT NULL DEFAULT 0 COMMENT ''审核状态：0正常 1待审核 2已驳回'' AFTER like_count',
    'DO 0');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- ---------- 2. post.idx_status：列表页固定按 status 过滤，需要索引 ----------
SET @idx_exists := (
    SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = 'zgcampus' AND TABLE_NAME = 'post' AND INDEX_NAME = 'idx_status'
);
SET @ddl := IF(@idx_exists = 0,
    'ALTER TABLE post ADD INDEX idx_status (status)',
    'DO 0');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- ---------- 3. report 表 ----------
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
    UNIQUE KEY uk_reporter_post (reporter_id, post_id),
    KEY idx_status_time (status, create_time),
    KEY idx_post (post_id)
) COMMENT '举报记录表';
