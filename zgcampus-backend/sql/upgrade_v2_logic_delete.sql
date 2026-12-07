-- =============================================
-- 升级脚本 v2：逻辑删除（软删除）
-- 适用于【已经建好库、已有数据】的环境
-- =============================================

USE zgcampus;

-- ---------------------------------------------
-- 只给 post 和 comment 加逻辑删除字段
--
-- 为什么 user 和 like_record 不加？这两张表都有唯一索引，
-- 加逻辑删除会踩坑：
--   1) user.username 上有唯一索引：用户"逻辑删除"后行还在，
--      用户名仍被占用 → 别人再也注册不了这个用户名
--   2) like_record (user_id, post_id) 有唯一索引 uk_user_post：
--      取消点赞后记录只是标记 deleted=1，用户想重新点赞时
--      插入新记录会撞唯一索引 → 点不了赞
-- 所以这两张表继续用物理删除（点赞记录本来也没有保留价值）
-- ---------------------------------------------

ALTER TABLE post
    ADD COLUMN deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删除 1已删除' AFTER update_time;

ALTER TABLE comment
    ADD COLUMN deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删除 1已删除' AFTER create_time;

-- 提示：重复执行会报 "Duplicate column name 'deleted'"，说明已经加过了，忽略即可。