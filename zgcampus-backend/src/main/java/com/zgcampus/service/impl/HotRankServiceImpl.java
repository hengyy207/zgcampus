package com.zgcampus.service.impl;

import com.zgcampus.common.RedisConstants;
import com.zgcampus.entity.Post;
import com.zgcampus.mapper.PostMapper;
import com.zgcampus.service.HotRankService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 热榜服务实现
 *
 * Redis 数据结构：ZSet（有序集合）
 *   key    : post:hot
 *   member : 帖子ID
 *   score  : 热度分 = 点赞数 × 3 + 浏览数 × 1
 *
 * 为什么用 ZSet 而不是 MySQL ORDER BY：
 * 1. ZINCRBY 可以一条命令就给某个帖子加分，天然维护好排序
 * 2. 取榜单用 ZREVRANGE 拿前 N 个就行，不用全表排序扫描
 * 3. 这正是"排行榜"这类需求的标准解法，也是 ZSet 最典型的应用场景
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HotRankServiceImpl implements HotRankService {

    /** 热度权重：一个赞相当于 3 次浏览 */
    private static final int LIKE_WEIGHT = 3;
    private static final int VIEW_WEIGHT = 1;

    /** 榜单缓存有效期（天）：过期后下次访问会按数据库重新算一遍 */
    private static final long HOT_CACHE_DAYS = 1;

    private final StringRedisTemplate stringRedisTemplate;
    private final PostMapper postMapper;

    @Override
    public void onView(Long postId) {
        addScore(postId, VIEW_WEIGHT);
    }

    @Override
    public void onLikeChange(Long postId, int likeDelta) {
        addScore(postId, likeDelta * LIKE_WEIGHT);
    }

    @Override
    public void removePost(Long postId) {
        try {
            stringRedisTemplate.opsForZSet().remove(RedisConstants.POST_HOT_KEY, String.valueOf(postId));
        } catch (Exception e) {
            // 热榜是辅助功能，Redis 异常不能影响删帖主流程
            log.warn("热榜移除失败：postId={}，原因：{}", postId, e.getMessage());
        }
    }

    @Override
    public List<Long> topPostIds(int limit) {
        try {
            ensureLoaded();
            Set<String> ids = stringRedisTemplate.opsForZSet()
                    .reverseRange(RedisConstants.POST_HOT_KEY, 0, limit - 1);
            if (ids == null || ids.isEmpty()) {
                return Collections.emptyList();
            }
            return ids.stream().map(Long::valueOf).collect(Collectors.toList());
        } catch (Exception e) {
            // Redis 不可用时返回空榜单，不影响首页其他部分
            log.warn("读取热榜失败，原因：{}", e.getMessage());
            return Collections.emptyList();
        }
    }

    /**
     * 加分（内部统一入口）
     * 注意：必须先确认榜单已加载，否则会往一个"空的"ZSet 里加分，
     * 结果是榜单里只剩这一个帖子，其他帖子的热度全丢了
     */
    private void addScore(Long postId, int delta) {
        try {
            ensureLoaded();
            stringRedisTemplate.opsForZSet()
                    .incrementScore(RedisConstants.POST_HOT_KEY, String.valueOf(postId), delta);
        } catch (Exception e) {
            log.warn("热度更新失败：postId={}，delta={}，原因：{}", postId, delta, e.getMessage());
        }
    }

    /**
     * 榜单不存在时（首次访问 / 已过期）按数据库现有数据重建
     * 数据库里的 like_count、view_count 本来就是实时维护的，所以重建出来的分数是准的
     */
    private void ensureLoaded() {
        if (Boolean.TRUE.equals(stringRedisTemplate.hasKey(RedisConstants.POST_HOT_KEY))) {
            return;
        }
        // @TableLogic 会自动过滤掉已逻辑删除的帖子
        List<Post> posts = postMapper.selectList(null);
        if (posts.isEmpty()) {
            return;
        }
        Set<ZSetOperations.TypedTuple<String>> tuples = posts.stream()
                .map(p -> ZSetOperations.TypedTuple.of(String.valueOf(p.getId()), calcScore(p)))
                .collect(Collectors.toSet());
        stringRedisTemplate.opsForZSet().add(RedisConstants.POST_HOT_KEY, tuples);
        stringRedisTemplate.expire(RedisConstants.POST_HOT_KEY, HOT_CACHE_DAYS, TimeUnit.DAYS);
        log.info("热榜已从数据库重建，共 {} 条", tuples.size());
    }

    /**
     * 热度分 = 点赞数 × 3 + 浏览数 × 1
     */
    private double calcScore(Post post) {
        int like = post.getLikeCount() == null ? 0 : post.getLikeCount();
        int view = post.getViewCount() == null ? 0 : post.getViewCount();
        return like * LIKE_WEIGHT + (double) view * VIEW_WEIGHT;
    }
}