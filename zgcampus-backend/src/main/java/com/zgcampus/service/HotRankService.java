package com.zgcampus.service;

import java.util.List;

/**
 * 帖子热榜服务
 *
 * 为什么单独抽一个服务，而不是塞进 PostService？
 * 热榜要同时被 PostServiceImpl（浏览、删帖）和 LikeServiceImpl（点赞）调用，
 * 如果写在 PostService 里，两个 Service 就会互相依赖形成循环依赖，导致启动失败。
 * 拆成只依赖 Redis + PostMapper 的独立服务，两边都可以安全注入。
 */
public interface HotRankService {

    /**
     * 帖子被浏览：热度按浏览权重加分
     */
    void onView(Long postId);

    /**
     * 点赞数发生变化：热度按点赞权重增减
     *
     * @param likeDelta +1 表示点赞，-1 表示取消点赞
     */
    void onLikeChange(Long postId, int likeDelta);

    /**
     * 删帖：把帖子从热榜中移除
     */
    void removePost(Long postId);

    /**
     * 取热度最高的 N 个帖子ID（按热度从高到低）
     */
    List<Long> topPostIds(int limit);
}