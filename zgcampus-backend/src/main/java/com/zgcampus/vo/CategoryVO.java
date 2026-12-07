package com.zgcampus.vo;

import lombok.Data;

/**
 * 帖子分类返回数据
 */
@Data
public class CategoryVO {

    /** 分类ID */
    private Long id;

    /** 分类名称 */
    private String name;
}
