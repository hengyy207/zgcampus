package com.zgcampus.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 评论分页查询参数
 * 评论一定挂在某篇帖子下，所以只要一个 postId + 公共分页参数就够了
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class CommentQueryDTO extends PageQueryDTO {

    /** 所属帖子ID（必填） */
    private Long postId;
}