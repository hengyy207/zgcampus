-- ============================================================
-- ⑦ 操作日志表（敏感操作的审计记录）
--
-- 【状态】已并入 sql/init.sql，新环境不需要再单独执行本文件。
--         保留此文件仅供"老数据库升级"（建表语句是 IF NOT EXISTS，重复执行安全）。
-- 执行方式：mysql -u root -p zgcampus < upgrade_v3_operation_log.sql
-- ============================================================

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