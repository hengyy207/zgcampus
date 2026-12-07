package com.zgcampus.service;

import java.util.Collection;
import java.util.Map;

/**
 * 浏览量服务
 *
 * 要解决的问题：原来每访问一次帖子就 UPDATE 一次 post.view_count。
 * 一篇热门帖子被频繁访问时，所有请求都在抢同一行的写锁，
 * 还会产生大量 binlog —— 浏览量这种"差一两个数也无所谓"的数据，
 * 完全没必要每次都落库。
 *
 * 方案：写请求只打到 Redis（HINCRBY，纯内存操作），
 * 定时任务每隔一段时间把攒下的增量合并成一条 SQL 批量写回 MySQL。
 * 这就是俗称的"写缓冲 / 异步落库"。
 */
public interface ViewCountService {

    /**
     * 记录一次浏览：只累加 Redis 计数器，不碰数据库
     */
    void recordView(Long postId);

    /**
     * 查询某帖子还没回写到数据库的浏览量（详情页展示实时值用）
     */
    long getPendingView(Long postId);

    /**
     * 批量查询多篇帖子的待回写浏览量（列表页用，一次 HMGET 取回，只取当前页那几个ID）
     */
    Map<Long, Long> getPendingViews(Collection<Long> postIds);

    /**
     * 帖子被删除时清掉它的待回写计数，避免攒着无用的数据
     */
    void clearPending(Long postId);

    /**
     * 执行一次回写：把 Redis 里攒的浏览量批量累加进数据库
     *
     * @return 本次回写涉及的帖子数量
     */
    int flushToDatabase();
}