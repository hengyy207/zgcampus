package com.zgcampus.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 评论实体，对应数据库 comment 表
 */
@Data
@TableName("comment")
public class Comment {

    /** 评论ID */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 评论者ID */
    private Long userId;

    /** 所属帖子ID */
    private Long postId;

    /** 评论内容 */
    private String content;

    /** 评论时间 */
    private LocalDateTime createTime;

    /**
     * 逻辑删除标记：0 未删除 / 1 已删除
     * 与 Post 同理，删除评论只是把这一列改成 1，记录仍然保留在库里
     */
    @TableLogic
    private Integer deleted;
}
