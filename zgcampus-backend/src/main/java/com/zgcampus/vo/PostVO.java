package com.zgcampus.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 帖子列表返回数据
 * 数据库存的是 user_id / category_id，前端需要的是作者名 / 分类名，所以用 VO 转换
 */
@Data
public class PostVO {

    /** 帖子ID */
    private Long id;

    /** 标题 */
    private String title;

    /** 内容摘要（列表页展示前若干字） */
    private String summary;

    /** 配图URL列表（列表页展示首图） */
    private List<String> images;

    /** 作者名 */
    private String author;

    /** 作者ID */
    private Long userId;

    /** 分类名 */
    private String category;

    /** 分类ID */
    private Long categoryId;

    /** 发布时间 */
    private LocalDateTime createTime;

    /** 点赞数量 */
    private Integer likeCount;

    /** 浏览数量 */
    private Integer viewCount;

    /**
     * 审核状态：0 正常 / 1 待审核 / 2 已驳回
     * 前台列表只会返回 0（过滤在 Service 里做），这个字段主要给
     * "我的帖子"和后台列表用，让作者知道自己那篇为什么没出现在广场上
     */
    private Integer status;
}
