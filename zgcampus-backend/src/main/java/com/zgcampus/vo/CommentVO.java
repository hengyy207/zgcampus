package com.zgcampus.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 评论返回数据
 */
@Data
public class CommentVO {

    /** 评论ID */
    private Long id;

    /** 评论内容 */
    private String content;
    /** 所属帖子ID（我的评论列表用于跳转） */
    private Long postId;

    /** 所属帖子标题 */
    private String postTitle;

    /** 评论者ID */
    private Long userId;

    /** 评论者用户名 */
    private String username;

    /** 评论者头像 */
    private String avatar;

    /** 评论时间 */
    private LocalDateTime createTime;
}
