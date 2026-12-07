-- =============================================
-- 升级脚本 v1：帖子配图
-- 适用于【已经建好库、已有数据】的环境
-- 执行方式：在 Navicat / 命令行里连上 zgcampus 库后执行本文件
-- =============================================

USE zgcampus;

-- post 表新增 images 字段：保存配图 URL，多张用英文逗号分隔
-- 例：/uploads/2026/10/20/a1b2c3.jpg,/uploads/2026/10/20/d4e5f6.jpg
ALTER TABLE post
    ADD COLUMN images VARCHAR(1000) DEFAULT '' COMMENT '配图URL，多张用英文逗号分隔' AFTER content;

-- 说明：如果重复执行本脚本，MySQL 会提示 "Duplicate column name 'images'"，
-- 说明字段已经加过了，忽略该报错即可。