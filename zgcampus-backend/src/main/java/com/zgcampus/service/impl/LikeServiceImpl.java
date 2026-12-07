package com.zgcampus.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.zgcampus.common.BusinessException;
import com.zgcampus.common.RedisConstants;
import com.zgcampus.common.ResultCode;
import com.zgcampus.entity.LikeRecord;
import com.zgcampus.entity.Post;
import com.zgcampus.mapper.LikeRecordMapper;
import com.zgcampus.mapper.PostMapper;
import com.zgcampus.security.SecurityUtils;
import com.zgcampus.service.HotRankService;
import com.zgcampus.service.LikeService;
import com.zgcampus.vo.LikeStatusVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 点赞服务实现类
 *
 * Redis 设计：
 * key:   like:users:{postId}      value: Set<userId>（点赞过该帖子的用户集合）
 * - 判断是否已点赞：SISMEMBER
 * - 统计点赞数量：SCARD（也同步维护 MySQL post.like_count，列表页直接用）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LikeServiceImpl extends ServiceImpl<LikeRecordMapper, LikeRecord> implements LikeService {

    /** 点赞集合缓存有效期（天） */
    private static final long LIKE_CACHE_DAYS = 1;

    private final StringRedisTemplate stringRedisTemplate;
    private final PostMapper postMapper;
    /** 帖子详情缓存模板，用于点赞变化后清除缓存 */
    private final RedisTemplate<String, Object> redisTemplate;
    /** 热榜服务：点赞数变化时同步调整热度分 */
    private final HotRankService hotRankService;

    @Override
    public LikeStatusVO toggleLike(Long postId) {
        Long userId = SecurityUtils.getUserId();

        // 1. 校验帖子存在
        Post post = postMapper.selectById(postId);
        if (post == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "帖子不存在");
        }

        String key = RedisConstants.LIKE_USERS_KEY + postId;
        // 2. 第一次操作该帖子时，把数据库已有点赞用户灌进 Redis
        loadLikeUsersToCache(postId, key);

        // 3. 判断当前用户是否已点赞 → 决定是取消还是新增
        boolean alreadyLiked = Boolean.TRUE.equals(stringRedisTemplate.opsForSet().isMember(key, String.valueOf(userId)));
        if (alreadyLiked) {
            // 已点赞 → 取消点赞
            stringRedisTemplate.opsForSet().remove(key, String.valueOf(userId));
            baseMapper.delete(new LambdaQueryWrapper<LikeRecord>()
                    .eq(LikeRecord::getUserId, userId)
                    .eq(LikeRecord::getPostId, postId));
            postMapper.update(null, new LambdaUpdateWrapper<Post>()
                    .eq(Post::getId, postId)
                    .setSql("like_count = like_count - 1"));
        } else {
            // 未点赞 → 点赞（唯一索引 uk_user_post 兜底防重复）
            stringRedisTemplate.opsForSet().add(key, String.valueOf(userId));
            try {
                LikeRecord record = new LikeRecord();
                record.setUserId(userId);
                record.setPostId(postId);
                record.setCreateTime(LocalDateTime.now());
                baseMapper.insert(record);
            } catch (DuplicateKeyException e) {
                // 并发下重复插入，说明已经点过赞了，无需重复计数
            }
            postMapper.update(null, new LambdaUpdateWrapper<Post>()
                    .eq(Post::getId, postId)
                    .setSql("like_count = like_count + 1"));
        }

        // 4. 点赞数变化 → 热榜同步加减分，并清除帖子详情缓存
        hotRankService.onLikeChange(postId, alreadyLiked ? -1 : 1);
        redisTemplate.delete(RedisConstants.POST_DETAIL_KEY + postId);

        // 5. 返回切换后的状态（点赞数量直接用 SCARD，Redis 就是计数缓存）
        LikeStatusVO vo = new LikeStatusVO();
        vo.setLiked(!alreadyLiked);
        Long count = stringRedisTemplate.opsForSet().size(key);
        vo.setLikeCount(count != null ? count.intValue() : 0);
        return vo;
    }

    @Override
    public LikeStatusVO getStatus(Long postId) {
        String key = RedisConstants.LIKE_USERS_KEY + postId;

        // 点赞数量：优先用 Redis 集合大小（这就是数量缓存），集合不存在则用帖子表的计数
        Long redisCount = stringRedisTemplate.opsForSet().size(key);
        Integer likeCount;
        if (redisCount != null) {
            likeCount = redisCount.intValue();
        } else {
            Post post = postMapper.selectById(postId);
            likeCount = post != null ? post.getLikeCount() : 0;
        }

        // 是否已点赞（游客未登录直接为 false）
        boolean liked = false;
        var currentUser = SecurityUtils.getCurrentUserOrNull();
        if (currentUser != null) {
            liked = isLiked(currentUser.getId(), postId);
        }

        LikeStatusVO vo = new LikeStatusVO();
        vo.setLiked(liked);
        vo.setLikeCount(likeCount);
        return vo;
    }

    @Override
    public boolean isLiked(Long userId, Long postId) {
        String key = RedisConstants.LIKE_USERS_KEY + postId;
        // Redis 集合已存在：直接判断成员
        if (Boolean.TRUE.equals(stringRedisTemplate.hasKey(key))) {
            return Boolean.TRUE.equals(stringRedisTemplate.opsForSet().isMember(key, String.valueOf(userId)));
        }
        // 集合不存在（未加载或已过期）：查一次数据库
        Long count = baseMapper.selectCount(new LambdaQueryWrapper<LikeRecord>()
                .eq(LikeRecord::getUserId, userId)
                .eq(LikeRecord::getPostId, postId));
        return count != null && count > 0;
    }

    @Override
    public void removeLikesByPost(Long postId) {
        // 先清数据库记录，再清集合缓存；缓存清掉后下次访问会回源重建，不会读到脏数据
        baseMapper.delete(new LambdaQueryWrapper<LikeRecord>().eq(LikeRecord::getPostId, postId));
        evictLikeCache(postId);
    }

    @Override
    public void evictLikeCache(Long postId) {
        // 清缓存是辅助操作，失败不影响主流程（缓存本身有 TTL 兜底）
        String key = RedisConstants.LIKE_USERS_KEY + postId;
        try {
            stringRedisTemplate.delete(key);
        } catch (Exception e) {
            log.warn("点赞集合缓存清除失败：{}，原因：{}", key, e.getMessage());
        }
    }

    /**
     * 把数据库中的点赞用户加载进 Redis 集合（只在集合不存在时执行）
     */
    private void loadLikeUsersToCache(Long postId, String key) {
        if (Boolean.TRUE.equals(stringRedisTemplate.hasKey(key))) {
            return;
        }
        List<LikeRecord> records = baseMapper.selectList(
                new LambdaQueryWrapper<LikeRecord>().eq(LikeRecord::getPostId, postId));
        if (records.isEmpty()) {
            // 没有历史点赞：不创建空集合（Redis 不支持空 Set），
            // 之后第一次点赞时 SADD 会自动创建
            return;
        }
        Set<String> userIds = records.stream()
                .map(r -> String.valueOf(r.getUserId()))
                .collect(Collectors.toSet());
        stringRedisTemplate.opsForSet().add(key, userIds.toArray(new String[0]));
        stringRedisTemplate.expire(key, LIKE_CACHE_DAYS, TimeUnit.DAYS);
    }
}
