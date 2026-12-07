package com.zgcampus.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 帖子分页查询参数（支持按分类过滤、关键字搜索）
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class PostQueryDTO extends PageQueryDTO {

    /** 分类ID（可选，为空查全部） */
    private Long categoryId;

    /** 标题关键字（可选，模糊搜索） */
    private String keyword;
}
