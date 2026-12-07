package com.zgcampus.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 帖子详情返回数据
 * 注意：这里**不再包含评论列表**。评论改为前端单独调 /comment/page 分页拉取，
 * 原因有两个：
 * 1. 评论多了以后，详情接口一次性返回全部评论会越来越慢，缓存体积也会膨胀
 * 2. 评论列表不进缓存后，发/删评论就不必再清掉整份详情缓存了
 * 详情里只保留 commentCount 这个数字，用于展示"评论 N"
 */
@Data
public class PostDetailVO {

    /** 帖子ID */
    private Long id;

    /** 标题 */
    private String title;

    /** 内容 */
    private String content;

    /** 配图URL列表 */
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

    /** 当前登录用户是否已点赞（未登录为 false） */
    private Boolean liked;

    /** 评论总数 */
    private Integer commentCount;

    /**
     * 审核状态：0 正常 / 1 待审核 / 2 已驳回
     * 详情页拿到 1 时会展示"审核中"提示，而不是直接 404 —— 前提是请求者
     * 是作者本人或管理员（其他人根本进不到这个分支，Service 里已经拦掉了）
     */
    private Integer status;
}
