package com.zgcampus.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 点赞记录实体，对应数据库 like_record 表
 * 注意：表名不能叫 like（SQL关键字）
 * 唯一索引 uk_user_post(user_id, post_id) 保证一个用户只能点赞一次
 */
@Data
@TableName("like_record")
public class LikeRecord {

    /** 主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 用户ID */
    private Long userId;

    /** 帖子ID */
    private Long postId;

    /** 点赞时间 */
    private LocalDateTime createTime;
}
