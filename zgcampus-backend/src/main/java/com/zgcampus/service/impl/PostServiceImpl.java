package com.zgcampus.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.zgcampus.dto.PostUpdateDTO;
import lombok.extern.slf4j.Slf4j;
import com.zgcampus.common.AuditConstants;
import com.zgcampus.common.BusinessException;
import com.zgcampus.common.DistributedLock;
import com.zgcampus.common.PageResult;
import com.zgcampus.common.RedisConstants;
import com.zgcampus.common.ResultCode;
import com.zgcampus.dto.PostCreateDTO;
import com.zgcampus.dto.PostQueryDTO;
import com.zgcampus.entity.Category;
import com.zgcampus.entity.Comment;
import com.zgcampus.entity.Post;
import com.zgcampus.entity.User;
import com.zgcampus.mapper.CategoryMapper;
import com.zgcampus.mapper.CommentMapper;
import com.zgcampus.mapper.PostMapper;
import com.zgcampus.mapper.UserMapper;
import com.zgcampus.security.SecurityUtils;
import com.zgcampus.service.HotRankService;
import com.zgcampus.service.LikeService;
import com.zgcampus.service.PostService;
import com.zgcampus.service.ViewCountService;
import com.zgcampus.vo.PostDetailVO;
import com.zgcampus.vo.PostVO;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 帖子服务实现类
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PostServiceImpl extends ServiceImpl<PostMapper, Post> implements PostService {

    /** 帖子详情缓存 key 前缀：post:detail:{id} */
    private static final String DETAIL_CACHE_KEY = RedisConstants.POST_DETAIL_KEY;

    /** 详情缓存重建锁的前缀 */
    private static final String DETAIL_LOCK_KEY = RedisConstants.POST_DETAIL_LOCK_KEY;

    /** 缓存基础有效期（秒）：30 分钟 */
    private static final long DETAIL_CACHE_SECONDS = 30 * 60;

    /**
     * 缓存过期时间随机抖动上限（秒）：实际 TTL = 30 分钟 + 0~5 分钟随机值
     * 用途是打散过期时间，见 writeDetailCache 的注释（防雪崩）
     */
    private static final int CACHE_TTL_JITTER_SECONDS = 5 * 60;

    /**
     * 空值缓存有效期（秒）：60 秒
     * 太短起不到防穿透作用，太长会让"刚创建、ID 恰好被查过"的帖子在短时间内仍然 404
     */
    private static final long NULL_CACHE_SECONDS = 60;

    /**
     * 空值标记：缓存里存这个字符串，表示"这个 ID 确实不存在"
     * 为什么不直接缓存 null：Redis 存不了 null，而且"没查到"和"缓存里没有"必须区分开，
     * 否则每次读到的都是 null，等于没缓存
     */
    private static final String NULL_VALUE_MARKER = "__NULL__";

    /** 缓存重建锁的有效期（秒）：比正常重建耗时（几十毫秒）大得多，防止锁提前过期 */
    private static final long DETAIL_LOCK_SECONDS = 10;

    /** 没抢到锁时，等别人重建缓存的轮询次数与间隔（5 × 50ms = 最多等 250ms） */
    private static final int LOCK_WAIT_RETRIES = 5;
    private static final long LOCK_WAIT_MILLIS = 50;

    private final UserMapper userMapper;
    private final CategoryMapper categoryMapper;
    private final CommentMapper commentMapper;
    private final RedisTemplate<String, Object> redisTemplate;
    private final LikeService likeService;
    /** 热榜服务（浏览加分、删帖移除榜单） */
    private final HotRankService hotRankService;
    /** 浏览量服务（Redis 缓冲计数 + 定时批量回写数据库） */
    private final ViewCountService viewCountService;
    /** 分布式锁（缓存重建互斥，防击穿） */
    private final DistributedLock distributedLock;

    @Override
    public void createPost(PostCreateDTO dto) {
        // 校验分类是否存在
        Category category = categoryMapper.selectById(dto.getCategoryId());
        if (category == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "分类不存在");
        }
        // 组装帖子对象（作者 = 当前登录用户）
        Post post = new Post();
        post.setUserId(SecurityUtils.getUserId());
        post.setCategoryId(dto.getCategoryId());
        post.setTitle(dto.getTitle());
        post.setContent(dto.getContent());
        // 配图：上传接口返回的 URL 列表，列表入库前拼成逗号分隔字符串
        post.setImages(joinImages(dto.getImages()));
        post.setViewCount(0);
        post.setLikeCount(0);
        post.setCreateTime(LocalDateTime.now());
        post.setUpdateTime(LocalDateTime.now());
        baseMapper.insert(post);
        // 清一次缓存：空值缓存的副作用是"查过但当时还不存在"的ID会被标记 60 秒，
        // 万一有人在帖子创建前就访问过这个ID，这里把标记清掉，避免新帖短暂不可见
        evictDetailCache(post.getId());
    }

    @Override
    public PageResult<PostVO> pagePosts(PostQueryDTO dto) {
        // 1. 构建查询条件：分类过滤 + 标题模糊搜索 + **只查正常状态**
        //    status = 0 这个条件必须写死在查询里，而不是查出来再在内存里 filter：
        //    先查后滤的话，分页的 total 和每页条数都是错的（一页 10 条，滤掉 3 条只剩 7 条）
        LambdaQueryWrapper<Post> wrapper = new LambdaQueryWrapper<Post>()
                .eq(Post::getStatus, AuditConstants.POST_STATUS_NORMAL)
                .eq(dto.getCategoryId() != null, Post::getCategoryId, dto.getCategoryId())
                .like(StringUtils.hasText(dto.getKeyword()), Post::getTitle, dto.getKeyword())
                .orderByDesc(Post::getCreateTime);
        // 2. 分页查询（MyBatis-Plus 分页插件）
        Page<Post> page = baseMapper.selectPage(new Page<>(dto.getPage(), dto.getSize()), wrapper);
        // 3. 转 VO（批量查作者名和分类名，避免 N+1 查询）
        List<PostVO> voList = convertToPostVOList(page.getRecords());
        return PageResult.of(voList, page.getTotal(), dto.getPage(), dto.getSize());
    }

    @Override
    public PageResult<PostVO> pagePostsForAdmin(PostQueryDTO dto) {
        // 后台列表不限制 status：管理员需要看到被举报转入待审核的内容，
        // 否则"审核页"里点进去的帖子在后台列表里反而找不到
        LambdaQueryWrapper<Post> wrapper = new LambdaQueryWrapper<Post>()
                .eq(dto.getCategoryId() != null, Post::getCategoryId, dto.getCategoryId())
                .like(StringUtils.hasText(dto.getKeyword()), Post::getTitle, dto.getKeyword())
                .orderByDesc(Post::getCreateTime);
        Page<Post> page = baseMapper.selectPage(new Page<>(dto.getPage(), dto.getSize()), wrapper);
        return PageResult.of(convertToPostVOList(page.getRecords()), page.getTotal(),
                dto.getPage(), dto.getSize());
    }

    @Override
    public PostDetailVO getDetail(Long id) {
        String cacheKey = DETAIL_CACHE_KEY + id;

        // 1. 先查 Redis 缓存（读取失败当作"未命中"，缓存问题不能拖垮接口）
        Object cached = readDetailCache(cacheKey);

        // 1.1 命中空值标记 → 这个 ID 确实不存在，直接拒绝，不再打数据库（防穿透）
        if (NULL_VALUE_MARKER.equals(cached)) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "帖子不存在");
        }

        PostDetailVO vo;
        if (cached instanceof PostDetailVO hit) {
            // 2. 缓存命中：动态字段（浏览数、点赞数、评论数）可能过期，用数据库最新值刷新
            Post post = baseMapper.selectById(id);
            if (post == null) {
                // 帖子已被删除，清掉脏缓存
                evictDetailCache(id);
                throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "帖子不存在");
            }
            vo = hit;
            vo.setViewCount(post.getViewCount());
            vo.setLikeCount(post.getLikeCount());
            // 评论数同理：评论已经不进缓存了，这个数字每次实时查，保证发/删评论后立刻准确
            vo.setCommentCount(countComments(id));
            // 审核状态也以数据库为准：缓存里可能是"上架时"的旧状态，
            // 如果只信缓存，帖子被判违规后详情页还能继续打开
            vo.setStatus(post.getStatus());
        } else {
            // 3. 缓存未命中：加锁重建（防击穿）
            //    热门帖子的缓存刚过期的那一瞬间，几十个请求会同时发现"缓存没了"，
            //    如果每个都去查库，数据库瞬间被同一份数据打爆（这就是击穿）
            vo = loadDetailWithMutex(id, cacheKey);
        }

        // 2.5 审核状态校验：待审核的内容对普通用户不可见
        //     放在浏览量统计之前，是因为"没资格看的人"不应该给帖子涨浏览量
        checkAuditVisible(vo);

        // 3. 浏览量 +1：不再直接 UPDATE 数据库，只在 Redis 计数器上累加
        //    （高频访问下"每次浏览都 UPDATE"会让所有请求抢同一行的写锁，还会刷爆 binlog）
        //    真正落库交给 ViewCountService 的定时任务，一批攒起来用一条 SQL 写回
        viewCountService.recordView(id);
        // 展示值 = 数据库里的值 + 还没回写的增量，保证用户看到的浏览量不会滞后
        vo.setViewCount(vo.getViewCount() + (int) viewCountService.getPendingView(id));
        // 浏览量变化 → 热榜同步加分（Redis ZINCRBY）
        hotRankService.onView(id);

        // 4. 当前用户是否已点赞（每个用户不同，不能放缓存，单独计算）
        User currentUser = SecurityUtils.getCurrentUserOrNull();
        if (currentUser != null) {
            try {
                vo.setLiked(likeService.isLiked(currentUser.getId(), id));
            } catch (Exception e) {
                // Redis 不可用时按未点赞展示，不影响浏览帖子
                log.warn("查询点赞状态失败，按未点赞展示：{}", e.getMessage());
                vo.setLiked(false);
            }
        } else {
            vo.setLiked(false);
        }
        return vo;
    }

    /**
     * 缓存未命中时重建详情（防缓存击穿）
     *
     * 做法：同一篇帖子在同一时刻只允许一个线程去查库重建，
     * 其他线程等它把缓存写好、直接读缓存 —— 数据库只会被查一次。
     */
    private PostDetailVO loadDetailWithMutex(Long id, String cacheKey) {
        String lockKey = DETAIL_LOCK_KEY + id;
        String token = distributedLock.tryLock(lockKey, Duration.ofSeconds(DETAIL_LOCK_SECONDS));

        // 没抢到锁：说明已经有人在重建了，等它把缓存写好后直接读，不要自己也冲去查库
        if (token == null) {
            for (int i = 0; i < LOCK_WAIT_RETRIES; i++) {
                sleepQuietly(LOCK_WAIT_MILLIS);
                Object cached = readDetailCache(cacheKey);
                if (cached instanceof PostDetailVO hit) {
                    return hit;
                }
                if (NULL_VALUE_MARKER.equals(cached)) {
                    throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "帖子不存在");
                }
            }
            // 等到超时还没好（重建特别慢，或者 Redis 异常导致压根没加上锁）：
            // 兜底直接查库。宁可多查一次数据库，也不能让用户看到一个错误的页面
            log.warn("等待缓存重建超时，降级直接查数据库：{}", cacheKey);
            return loadDetailFromDb(id);
        }

        try {
            // 双重检查：抢到锁不等于缓存还是空的 ——
            // 前一个线程可能刚写完缓存才释放锁，我这会儿进来它已经是有的了
            Object cached = readDetailCache(cacheKey);
            if (cached instanceof PostDetailVO hit) {
                return hit;
            }
            if (NULL_VALUE_MARKER.equals(cached)) {
                throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "帖子不存在");
            }

            PostDetailVO vo;
            try {
                vo = loadDetailFromDb(id);
            } catch (BusinessException e) {
                // 帖子不存在：写入空值缓存，防止同一个不存在的 ID 被反复打到数据库（防穿透）
                writeNullMarker(cacheKey);
                throw e;
            }
            writeDetailCache(cacheKey, vo);
            return vo;
        } finally {
            // 无论成功失败都要解锁，否则其他线程得干等到锁 TTL 过期
            distributedLock.unlock(lockKey, token);
        }
    }

    /** 读详情缓存：异常时返回 null（当作未命中），让流程回源数据库 */
    private Object readDetailCache(String cacheKey) {
        try {
            return redisTemplate.opsForValue().get(cacheKey);
        } catch (Exception e) {
            log.warn("帖子详情缓存读取失败，回源数据库：{}，原因：{}", cacheKey, e.getMessage());
            return null;
        }
    }

    /**
     * 写详情缓存
     *
     * TTL 是"基础值 + 随机抖动"而不是固定的 30 分钟 —— 这是防缓存雪崩的关键：
     * 如果所有帖子都在同一时间被写进缓存，30 分钟后它们会**同一秒集体失效**，
     * 请求瞬间全部压到数据库上。加个随机值把过期时间打散，压力就被摊平了。
     */
    private void writeDetailCache(String cacheKey, PostDetailVO vo) {
        long ttlSeconds = DETAIL_CACHE_SECONDS
                + ThreadLocalRandom.current().nextInt(CACHE_TTL_JITTER_SECONDS);
        try {
            redisTemplate.opsForValue().set(cacheKey, vo, ttlSeconds, TimeUnit.SECONDS);
        } catch (Exception e) {
            // 写缓存失败不影响本次返回（下次请求重新查库即可）
            log.warn("帖子详情缓存写入失败：{}，原因：{}", cacheKey, e.getMessage());
        }
    }

    /** 写入空值标记（防穿透）：TTL 很短，只拦住短时间内的重复查询 */
    private void writeNullMarker(String cacheKey) {
        try {
            redisTemplate.opsForValue()
                    .set(cacheKey, NULL_VALUE_MARKER, NULL_CACHE_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("空值缓存写入失败：{}，原因：{}", cacheKey, e.getMessage());
        }
    }

    /** 等锁期间的小睡；被中断时恢复中断标记（不要悄悄吞掉中断信号） */
    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * 审核可见性校验
     *
     * 规则：正常（0）谁都能看；待审核（1）只有作者本人和管理员能看。
     * 为什么不用 403 而用 404：对普通用户来说，"这篇帖子存在但你不能看"
     * 本身就是信息泄露（能探测到某个 ID 被举报下架了）。
     * 统一回 404 + "正在审核中"，既挡住了内容，又不透露审核队列的存在。
     */
    private void checkAuditVisible(PostDetailVO vo) {
        Integer status = vo.getStatus();
        if (status == null || status == AuditConstants.POST_STATUS_NORMAL) {
            return;
        }
        // 注意：这里**不能**用 SecurityUtils.isAdmin()。
        // 它内部调的是 getCurrentUser()，游客上下文里会直接抛 401 ——
        // 结果就是"游客看一篇待审核帖子"返回的是"请先登录"，而不是"内容不存在"，
        // 既暴露了审核队列的存在，也和接口的语义对不上。
        // 必须用 getCurrentUserOrNull()，让游客走"查不到"这条路。
        User currentUser = SecurityUtils.getCurrentUserOrNull();
        if (currentUser == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "该内容正在审核中，暂不可见");
        }
        if ("ADMIN".equals(currentUser.getRole())) {
            return;
        }
        if (currentUser.getId().equals(vo.getUserId())) {
            // 作者本人可见，前端会展示"审核中"的提示条，避免作者以为自己帖子凭空消失
            return;
        }
        throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "该内容正在审核中，暂不可见");
    }

    @Override
    public void deletePost(Long id) {
        Post post = baseMapper.selectById(id);
        if (post == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "帖子不存在");
        }
        // 权限判断：本人 或 管理员 才能删除
        Long currentUserId = SecurityUtils.getUserId();
        boolean isOwner = post.getUserId().equals(currentUserId);
        if (!isOwner && !SecurityUtils.isAdmin()) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "只能删除自己的帖子");
        }
        // 删除帖子及其评论、点赞记录（like_record 不删会残留指向已删帖子的脏数据，
        // Redis 里的点赞集合也要一并失效）
        commentMapper.delete(new LambdaQueryWrapper<Comment>().eq(Comment::getPostId, id));
        likeService.removeLikesByPost(id);
        baseMapper.deleteById(id);
        // 清除详情缓存，并把帖子从热榜中移除
        evictDetailCache(id);
        hotRankService.removePost(id);
        // 帖子已删除，它在 Redis 里攒的待回写浏览量也一起清掉，不必再写进数据库
        viewCountService.clearPending(id);
    }

    @Override
    public void updatePost(Long id, PostUpdateDTO dto) {
        // 1. 帖子必须存在
        Post post = baseMapper.selectById(id);
        if (post == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "帖子不存在");
        }
        // 2. 权限校验：本人 或 管理员（与 deletePost 口径一致）
        Long currentUserId = SecurityUtils.getUserId();
        boolean isOwner = post.getUserId().equals(currentUserId);
        if (!isOwner && !SecurityUtils.isAdmin()) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "只能编辑自己的帖子");
        }
        // 3. 分类变更时校验新分类存在
        if (dto.getCategoryId() != null
                && !dto.getCategoryId().equals(post.getCategoryId())
                && categoryMapper.selectById(dto.getCategoryId()) == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "分类不存在");
        }
        // 4. 组装更新对象（只改允许编辑的字段，userId/浏览量/点赞数不动）
        Post update = new Post();
        update.setId(id);
        update.setTitle(dto.getTitle());
        update.setContent(dto.getContent());
        update.setCategoryId(dto.getCategoryId());
        update.setImages(joinImages(dto.getImages()));
        update.setUpdateTime(LocalDateTime.now());
        baseMapper.updateById(update);
        // 5. 关键：清详情缓存，否则详情页仍返回旧内容
        evictDetailCache(id);
    }

    @Override
    public PageResult<PostVO> pageMyPosts(PostQueryDTO dto) {
        // 数据权限核心：条件强制带上当前用户ID，杜绝越权看别人
        Long currentUserId = SecurityUtils.getUserId();
        LambdaQueryWrapper<Post> wrapper = new LambdaQueryWrapper<Post>()
                .eq(Post::getUserId, currentUserId)
                .eq(dto.getCategoryId() != null, Post::getCategoryId, dto.getCategoryId())
                .like(StringUtils.hasText(dto.getKeyword()), Post::getTitle, dto.getKeyword())
                .orderByDesc(Post::getCreateTime);
        Page<Post> page = baseMapper.selectPage(new Page<>(dto.getPage(), dto.getSize()), wrapper);
        List<PostVO> voList = convertToPostVOList(page.getRecords());
        return PageResult.of(voList, page.getTotal(), dto.getPage(), dto.getSize());
    }

    @Override
    public List<PostVO> listHotPosts(int limit) {
        // 1. 从 Redis ZSet 取出热度最高的帖子ID（已按分数从高到低排好）
        List<Long> postIds = hotRankService.topPostIds(limit);
        if (postIds.isEmpty()) {
            return Collections.emptyList();
        }
        // 2. 批量查数据库（@TableLogic 会自动过滤掉已删除的帖子）
        Map<Long, Post> postMap = baseMapper.selectBatchIds(postIds).stream()
                .collect(Collectors.toMap(Post::getId, Function.identity()));
        // 3. 关键：selectBatchIds 返回的顺序是不保证的（底层是 IN 查询），
        //    必须按 ZSet 给出的顺序重排，否则热榜顺序就乱了
        List<Post> ordered = postIds.stream()
                .map(postMap::get)
                .filter(Objects::nonNull)   // 榜单里可能残留已删帖子的ID，跳过
                // 待审核的帖子不在热榜展示：热榜是 Redis 里的 ZSet，不归 SQL 管，
                // 只能在这里过滤。之所以不在举报时把帖子从榜单删掉，是因为审核可能被驳回，
                // 删了还得重新算分数，反而容易出错
                .filter(p -> p.getStatus() == null
                        || p.getStatus() == AuditConstants.POST_STATUS_NORMAL)
                .collect(Collectors.toList());
        return convertToPostVOList(ordered);
    }

    @Override
    public void evictDetailCache(Long postId) {
        // 清缓存是辅助操作，失败不影响主流程（缓存本身有 TTL 兜底）
        try {
            redisTemplate.delete(DETAIL_CACHE_KEY + postId);
        } catch (Exception e) {
            log.warn("帖子详情缓存清除失败：{}，原因：{}", DETAIL_CACHE_KEY + postId, e.getMessage());
        }
    }

    /**
     * 从数据库加载帖子详情（帖子 + 作者 + 分类 + 评论总数）
     */
    private PostDetailVO loadDetailFromDb(Long id) {
        // 1. 查帖子
        Post post = baseMapper.selectById(id);
        if (post == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "帖子不存在");
        }
        // 2. 查作者、分类
        User author = userMapper.selectById(post.getUserId());
        Category category = categoryMapper.selectById(post.getCategoryId());

        // 3. 组装 VO（评论列表由前端单独分页拉取，这里只给一个总数）
        PostDetailVO vo = new PostDetailVO();
        vo.setId(post.getId());
        vo.setTitle(post.getTitle());
        vo.setContent(post.getContent());
        vo.setUserId(post.getUserId());
        vo.setAuthor(author != null ? author.getUsername() : "未知用户");
        vo.setCategoryId(post.getCategoryId());
        vo.setCategory(category != null ? category.getName() : "未分类");
        vo.setCreateTime(post.getCreateTime());
        vo.setViewCount(post.getViewCount());
        vo.setLikeCount(post.getLikeCount());
        vo.setImages(splitImages(post.getImages()));
        vo.setCommentCount(countComments(id));
        vo.setStatus(post.getStatus());
        return vo;
    }

    /**
     * 统计某帖子的评论数
     * 用 selectCount 走 COUNT(*) 聚合，不会把评论内容捞回内存；
     * 实体的 @TableLogic 会自动加上 deleted = 0 条件，已删除的评论不计入
     */
    private Integer countComments(Long postId) {
        Long count = commentMapper.selectCount(
                new LambdaQueryWrapper<Comment>().eq(Comment::getPostId, postId));
        return count == null ? 0 : count.intValue();
    }

    /**
     * 批量把 Post 转成 PostVO（一次性查出所有作者、分类，避免逐条查询）
     */
    private List<PostVO> convertToPostVOList(List<Post> posts) {
        if (posts == null || posts.isEmpty()) {
            return Collections.emptyList();
        }
        // 收集所有作者ID、分类ID，批量查询
        List<Long> userIds = posts.stream().map(Post::getUserId).distinct().collect(Collectors.toList());
        List<Long> categoryIds = posts.stream().map(Post::getCategoryId).distinct().collect(Collectors.toList());
        Map<Long, User> userMap = userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        Map<Long, Category> categoryMap = categoryMapper.selectBatchIds(categoryIds).stream()
                .collect(Collectors.toMap(Category::getId, Function.identity()));
        // 补上还没回写数据库的浏览量：数据库里的 view_count 最多滞后一个回写周期，
        // 这里加上 Redis 里的增量，列表页和详情页显示的数字才一致
        // （只取当前这批帖子的值，一次 HMGET，和分页大小同级，不会随数据量膨胀）
        Map<Long, Long> pendingViews = viewCountService.getPendingViews(
                posts.stream().map(Post::getId).collect(Collectors.toList()));

        return posts.stream().map(post -> {
            PostVO vo = new PostVO();
            vo.setId(post.getId());
            vo.setTitle(post.getTitle());
            // 列表页只展示内容摘要
            String content = post.getContent();
            vo.setSummary(content != null && content.length() > 60 ? content.substring(0, 60) + "..." : content);
            vo.setUserId(post.getUserId());
            User author = userMap.get(post.getUserId());
            vo.setAuthor(author != null ? author.getUsername() : "未知用户");
            vo.setCategoryId(post.getCategoryId());
            Category category = categoryMap.get(post.getCategoryId());
            vo.setCategory(category != null ? category.getName() : "未分类");
            vo.setCreateTime(post.getCreateTime());
            vo.setLikeCount(post.getLikeCount());
            vo.setViewCount(post.getViewCount() + pendingViews.getOrDefault(post.getId(), 0L).intValue());
            vo.setImages(splitImages(post.getImages()));
            vo.setStatus(post.getStatus());
            return vo;
        }).collect(Collectors.toList());
    }

    /**
     * 把配图 URL 列表拼成逗号分隔字符串入库
     */
    private String joinImages(List<String> images) {
        if (images == null || images.isEmpty()) {
            return "";
        }
        return String.join(",", images);
    }

    /**
     * 把库里逗号分隔的配图字段解析成列表返回给前端
     */
    private List<String> splitImages(String images) {
        if (!StringUtils.hasText(images)) {
            return Collections.emptyList();
        }
        return Arrays.stream(images.split(","))
                .filter(StringUtils::hasText)
                .collect(Collectors.toList());
    }

    // ==================== 内容治理（审核状态机） ====================

    /**
     * 正常（0）→ 待审核（1）
     *
     * 关键细节：更新语句里带上 `status = 0` 这个前置条件（乐观的"状态机迁移"），
     * 而不是简单 UPDATE ... SET status = 1 WHERE id = ?。
     * 理由是并发安全：如果管理员正好同时把这篇帖子判了违规（status = 2），
     * 不加前置条件的写法会把它又"捞回"待审核，变成审核不掉的幽灵帖子。
     * 带上前置条件后，这条 UPDATE 只对"当前确实正常"的帖子生效，天然幂等。
     */
    @Override
    public void markPending(Long postId) {
        if (postId == null) {
            return;
        }
        try {
            int rows = baseMapper.update(null, new LambdaUpdateWrapper<Post>()
                    .eq(Post::getId, postId)
                    .eq(Post::getStatus, AuditConstants.POST_STATUS_NORMAL)
                    .set(Post::getStatus, AuditConstants.POST_STATUS_PENDING));
            if (rows > 0) {
                // 状态变了，缓存里那份"正常帖"必须立刻作废，否则详情页还能打开
                evictDetailCache(postId);
                log.info("帖子转入待审核：postId={}", postId);
            }
        } catch (Exception e) {
            // 审核状态是治理动作，Redis 异常可以容忍（有 TTL 兜底），数据库异常不该被吞
            log.warn("转入待审核失败：postId={}，原因：{}", postId, e.getMessage());
        }
    }

    /**
     * 待审核（1）→ 正常（0）
     *
     * 必须显式判断"当前确实是待审核"才恢复：
     * 如果把条件写成 `status != 0`，会把已驳回（2）的帖子也放出来 ——
     * 那相当于管理员判了违规，用户举报被驳回一次就自动复活了。
     */
    @Override
    public void restoreFromPending(Long postId) {
        if (postId == null) {
            return;
        }
        try {
            int rows = baseMapper.update(null, new LambdaUpdateWrapper<Post>()
                    .eq(Post::getId, postId)
                    .eq(Post::getStatus, AuditConstants.POST_STATUS_PENDING)
                    .set(Post::getStatus, AuditConstants.POST_STATUS_NORMAL));
            if (rows > 0) {
                evictDetailCache(postId);
                log.info("帖子恢复上架：postId={}", postId);
            }
        } catch (Exception e) {
            log.warn("恢复帖子失败：postId={}，原因：{}", postId, e.getMessage());
        }
    }

    /**
     * 管理员判定违规 → 逻辑删除 + 标记已驳回
     *
     * 和 deletePost 的差别只有两处：
     * 1. 不做"本人或管理员"校验（调用方是审核流程，已由 Security 的 hasRole("ADMIN") 把关）
     * 2. 先把 status 置为 2 再逻辑删除，留下"这篇是被判违规下架的"痕迹
     *
     * 清理动作必须和 deletePost 保持一致：评论、点赞记录、详情缓存、热榜、待回写浏览量，
     * 少清一样就会留下脏数据（比如帖子删了但热榜里还有它）。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeByModeration(Long postId) {
        Post post = baseMapper.selectById(postId);
        if (post == null) {
            // 幂等：已经被作者删除、或前一个管理员处理过，直接返回
            return;
        }
        commentMapper.delete(new LambdaQueryWrapper<Comment>().eq(Comment::getPostId, postId));
        likeService.removeLikesByPost(postId);

        baseMapper.update(null, new LambdaUpdateWrapper<Post>()
                .eq(Post::getId, postId)
                .set(Post::getStatus, AuditConstants.POST_STATUS_REJECTED));
        baseMapper.deleteById(postId);

        evictDetailCache(postId);
        hotRankService.removePost(postId);
        viewCountService.clearPending(postId);
        log.info("帖子因违规被移除：postId={}，作者={}", postId, post.getUserId());
    }
}
