package com.zgcampus.service.impl;

import com.zgcampus.common.RedisConstants;
import com.zgcampus.dto.ViewDeltaDTO;
import com.zgcampus.mapper.PostMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 浏览量回写单元测试（⑨ 的核心逻辑）
 *
 * 重点验证三件事：
 * 1. 用 RENAME 原子换出，而不是"先读后删"（后者会丢数据）
 * 2. 增量被正确组装成批量更新参数
 * 3. 数据库写失败时，增量要能被还回去，不能凭空消失
 */
@ExtendWith(MockitoExtension.class)
class ViewCountServiceImplTest {

    private static final String PENDING_KEY = RedisConstants.VIEW_DELTA_KEY;

    @Mock
    private StringRedisTemplate stringRedisTemplate;

    @Mock
    private HashOperations<String, Object, Object> hashOperations;

    @Mock
    private PostMapper postMapper;

    @InjectMocks
    private ViewCountServiceImpl viewCountService;

    /** 构造"有两篇帖子待回写"的 Redis 数据 */
    private Map<Object, Object> pendingData() {
        Map<Object, Object> data = new HashMap<>();
        data.put("13", "5");
        data.put("7", "2");
        return data;
    }

    @Test
    @DisplayName("回写成功：原子换出 → 批量更新 → 删临时 key")
    void flushSuccess() {
        when(stringRedisTemplate.hasKey(PENDING_KEY)).thenReturn(true);
        when(stringRedisTemplate.opsForHash()).thenReturn(hashOperations);
        when(hashOperations.entries(anyString())).thenReturn(pendingData());
        when(postMapper.batchAddViewCount(anyList())).thenReturn(2);

        int flushed = viewCountService.flushToDatabase();

        assertThat(flushed).isEqualTo(2);
        // 【关键断言】用的是 RENAME 原子换出，而不是读完之后直接 DEL
        verify(stringRedisTemplate).rename(eq(PENDING_KEY), startsWith(PENDING_KEY + ":flushing:"));

        // 增量被正确组装成 (帖子ID, 增量) 列表，交给一条 SQL 批量累加
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ViewDeltaDTO>> captor = ArgumentCaptor.forClass(List.class);
        verify(postMapper).batchAddViewCount(captor.capture());
        assertThat(captor.getValue())
                .extracting(ViewDeltaDTO::getId, ViewDeltaDTO::getDelta)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(13L, 5L),
                        org.assertj.core.groups.Tuple.tuple(7L, 2L));

        // 数据库写成功之后，才删临时 key
        verify(stringRedisTemplate).delete(startsWith(PENDING_KEY + ":flushing:"));
    }

    @Test
    @DisplayName("没有待回写数据：直接返回 0，不做任何多余操作")
    void flushWhenNothingPending() {
        when(stringRedisTemplate.hasKey(PENDING_KEY)).thenReturn(false);

        assertThat(viewCountService.flushToDatabase()).isZero();

        verify(stringRedisTemplate, never()).rename(anyString(), anyString());
        verify(postMapper, never()).batchAddViewCount(anyList());
    }

    @Test
    @DisplayName("回写失败：增量必须还回待回写队列，等下轮重试")
    void flushFailureRollsBack() {
        when(stringRedisTemplate.hasKey(PENDING_KEY)).thenReturn(true);
        when(stringRedisTemplate.opsForHash()).thenReturn(hashOperations);
        when(hashOperations.entries(anyString())).thenReturn(pendingData());
        when(postMapper.batchAddViewCount(anyList()))
                .thenThrow(new RuntimeException("数据库连接中断"));

        int flushed = viewCountService.flushToDatabase();

        assertThat(flushed).isZero();
        // 数据被原样加回主 key，一个都没丢
        verify(hashOperations).increment(PENDING_KEY, "13", 5L);
        verify(hashOperations).increment(PENDING_KEY, "7", 2L);
        // 临时 key 也要清掉，避免残留
        verify(stringRedisTemplate).delete(startsWith(PENDING_KEY + ":flushing:"));
    }

    @Test
    @DisplayName("增量非法（空值/非数字）时跳过，不能把脏数据写进数据库")
    void flushSkipsInvalidDelta() {
        Map<Object, Object> dirty = new HashMap<>();
        dirty.put("13", "5");
        dirty.put("7", "abc");
        dirty.put("9", null);

        when(stringRedisTemplate.hasKey(PENDING_KEY)).thenReturn(true);
        when(stringRedisTemplate.opsForHash()).thenReturn(hashOperations);
        when(hashOperations.entries(anyString())).thenReturn(dirty);
        when(postMapper.batchAddViewCount(anyList())).thenReturn(1);

        viewCountService.flushToDatabase();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ViewDeltaDTO>> captor = ArgumentCaptor.forClass(List.class);
        verify(postMapper).batchAddViewCount(captor.capture());
        assertThat(captor.getValue()).hasSize(1);
        assertThat(captor.getValue().get(0).getId()).isEqualTo(13L);
    }

    @Test
    @DisplayName("记录浏览：只写 Redis 计数器，一条 HINCRBY 就够")
    void recordViewOnlyTouchesRedis() {
        when(stringRedisTemplate.opsForHash()).thenReturn(hashOperations);

        viewCountService.recordView(13L);

        verify(hashOperations).increment(PENDING_KEY, "13", 1L);
        // 绝不能在这里碰数据库——"看一次帖子写一次库"正是 ⑨ 要消灭的行为
        verifyNoInteractions(postMapper);
    }
}