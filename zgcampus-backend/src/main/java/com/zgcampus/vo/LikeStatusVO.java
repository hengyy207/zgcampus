package com.zgcampus.vo;

import lombok.Data;

/**
 * 点赞状态返回数据
 */
@Data
public class LikeStatusVO {

    /** 当前用户是否已点赞 */
    private Boolean liked;

    /** 最新点赞数量 */
    private Integer likeCount;
}
