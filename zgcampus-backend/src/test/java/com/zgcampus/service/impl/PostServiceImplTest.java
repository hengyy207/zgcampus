package com.zgcampus.service.impl;

import com.zgcampus.common.AuditConstants;
import com.zgcampus.common.BusinessException;
import com.zgcampus.common.DistributedLock;
import com.zgcampus.entity.Post;
import com.zgcampus.mapper.CategoryMapper;
import com.zgcampus.mapper.CommentMapper;
import com.zgcampus.mapper.PostMapper;
import com.zgcampus.mapper.UserMapper;
import com.zgcampus.service.HotRankService;
import com.zgcampus.service.LikeService;
import com.zgcampus.service.ViewCountService;
import com.zgcampus.vo.PostDetailVO;
import com.zgcampus.vo.PostVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 帖子详情缓存（⑩）与热榜顺序（④）的单元测试
 *
 * 这两个点都是"写错了不报错、但线上会出事"的地方，
 * 正好用单元测试把它们钉死：
 * 1. 缓存穿透防护 —— 不存在的 ID 不能反复打数据库
 * 2. 热榜顺序 —— selectBatchIds 不保证顺序，必须按 ZSet 的顺序重排
 */
@ExtendWith(MockitoExtension.class)
class PostServiceImplTest {

    private static final String CACHE_KEY = "post:detail:999";
    private static final String LOCK_KEY = "post:detail:lock:999";

    @Mock
    private UserMapper userMapper;
    @Mock
    private CategoryMapper categoryMapper;
    @Mock
    private CommentMapper commentMapper;
    @Mock
    private RedisTemplate<String, Object> redisTemplate;
    @Mock
    private ValueOperations<String, Object> valueOperations;
    @Mock
    private LikeService likeService;
    @Mock
    private HotRankService hotRankService;
    @Mock
    private ViewCountService viewCountService;
    @Mock
    private DistributedLock distributedLock;
    @Mock
    private PostMapper postMapper;

    private PostServiceImpl postService;

    @BeforeEach
    void setUp() {
        // 依赖顺序 = PostServiceImpl 中 final 字段的声明顺序
        postService = new PostServiceImpl(userMapper, categoryMapper, commentMapper,
                redisTemplate, likeService, hotRankService, viewCountService, distributedLock);
        // baseMapper 是 MyBatis-Plus 父类 ServiceImpl 的字段，平时由 Spring 注入，
        // 单元测试里没有容器，只能手动塞进去
        ReflectionTestUtils.setField(postService, "baseMapper", postMapper);
    }

    @Test
    @DisplayName("防穿透：命中空值标记 → 直接 404，一次数据库都不查")
    void nullMarkerHitsWithoutTouchingDatabase() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(CACHE_KEY)).thenReturn("__NULL__");

        assertThatThrownBy(() -> postService.getDetail(999L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("帖子不存在");

        // 这就是防穿透的意义：重复请求同一个不存在的 ID，不会再打数据库
        verifyNoInteractions(postMapper);
        verifyNoInteractions(commentMapper);
    }

    @Test
    @DisplayName("防穿透：缓存未命中且帖子不存在 → 写入 60 秒的空值标记，并释放锁")
    void missingPostWritesNullMarkerAndReleasesLock() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(CACHE_KEY)).thenReturn(null);          // 缓存未命中
        when(distributedLock.tryLock(anyString(), any())).thenReturn("token-1");
        when(postMapper.selectById(999L)).thenReturn(null);             // 数据库也没有

        assertThatThrownBy(() -> postService.getDetail(999L))
                .isInstanceOf(BusinessException.class);

        // 空值标记落缓存，TTL 只有 60 秒（太长会让新帖子短暂查不到）
        verify(valueOperations).set(eq(CACHE_KEY), eq("__NULL__"), eq(60L), eq(TimeUnit.SECONDS));
        // 锁必须在 finally 里释放，否则后续请求得干等锁过期
        verify(distributedLock).unlock(eq(LOCK_KEY), eq("token-1"));
    }

    @Test
    @DisplayName("热榜顺序：数据库 IN 查询返回乱序时，必须按 Redis ZSet 的顺序重排")
    void hotRankKeepsZsetOrder() {
        // ZSet 给出的顺序是 7 → 13
        when(hotRankService.topPostIds(2)).thenReturn(List.of(7L, 13L));
        // 但 selectBatchIds 底层是 IN 查询，返回顺序不保证 —— 这里故意给成 13 → 7
        when(postMapper.selectBatchIds(anyList())).thenReturn(List.of(post(13L), post(7L)));
        // 转 VO 时会批量查作者和分类，给个空列表避免 NPE
        when(userMapper.selectBatchIds(anyList())).thenReturn(List.of());
        when(categoryMapper.selectBatchIds(anyList())).thenReturn(List.of());

        List<PostVO> result = postService.listHotPosts(2);

        // 如果忘了重排，这里就会变成 [13, 7]，热榜顺序就乱了
        assertThat(result).extracting(PostVO::getId).containsExactly(7L, 13L);
    }

    @Test
    @DisplayName("热榜：榜单里残留已删除帖子的 ID 时，直接跳过而不是抛 NPE")
    void hotRankSkipsDeletedPosts() {
        when(hotRankService.topPostIds(2)).thenReturn(List.of(7L, 404L));
        when(postMapper.selectBatchIds(anyList())).thenReturn(List.of(post(7L)));   // 404 查不到
        when(userMapper.selectBatchIds(anyList())).thenReturn(List.of());
        when(categoryMapper.selectBatchIds(anyList())).thenReturn(List.of());

        List<PostVO> result = postService.listHotPosts(2);

        assertThat(result).extracting(PostVO::getId).containsExactly(7L);
    }

    @Test
    @DisplayName("审核可见性：游客访问待审核帖子 → 404「审核中」，不能是 401「请先登录」")
    void guestCannotViewPendingPost() {
        PostDetailVO cached = new PostDetailVO();
        cached.setId(20L);
        cached.setUserId(1L);
        cached.setTitle("待审核的帖子");

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("post:detail:20")).thenReturn(cached);
        Post pending = post(20L);
        pending.setStatus(AuditConstants.POST_STATUS_PENDING);
        when(postMapper.selectById(20L)).thenReturn(pending);
        when(commentMapper.selectCount(any())).thenReturn(0L);

        // 这里踩过一次坑：判断管理员身份如果用 SecurityUtils.isAdmin()，
        // 它内部会调 getCurrentUser()，游客上下文直接抛 401 ——
        // 于是"内容不存在"变成了"请先登录"，既泄露审核队列存在，语义也不对
        assertThatThrownBy(() -> postService.getDetail(20L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("审核中");
    }

    private Post post(Long id) {
        Post post = new Post();
        post.setId(id);
        post.setTitle("帖子" + id);
        post.setUserId(1L);
        post.setCategoryId(1L);
        post.setViewCount(0);
        post.setLikeCount(0);
        return post;
    }
}