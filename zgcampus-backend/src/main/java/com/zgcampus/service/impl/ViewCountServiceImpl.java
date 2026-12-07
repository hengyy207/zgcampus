package com.zgcampus.service.impl;

import com.zgcampus.common.RedisConstants;
import com.zgcampus.dto.ViewDeltaDTO;
import com.zgcampus.mapper.PostMapper;
import com.zgcampus.service.ViewCountService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 浏览量服务实现：Redis 缓冲 + 定时批量回写
 *
 * Redis 数据结构：Hash
 *   key   : post:view:delta
 *   field : 帖子ID
 *   value : 还没写进数据库的浏览数（字符串数字）
 *
 * 为什么用 Hash 而不是每个帖子一个 key：
 * 1. 回写时可以一次把整批数据捞出来（HGETALL / RENAME），不用先 KEYS 扫一遍
 * 2. 一个 key 比 N 个 key 省内存、少一次网络往返
 * 3. 浏览计数天然是"字段级自增"，HINCRBY 正好对口
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ViewCountServiceImpl implements ViewCountService {

    private final StringRedisTemplate stringRedisTemplate;
    private final PostMapper postMapper;

    // ---------------------------------------------------------------- 写入侧

    @Override
    public void recordView(Long postId) {
        if (postId == null) {
            return;
        }
        try {
            stringRedisTemplate.opsForHash()
                    .increment(RedisConstants.VIEW_DELTA_KEY, postId.toString(), 1);
        } catch (Exception e) {
            // 浏览量不是关键数据（少算几次无所谓），Redis 异常绝不能让"看帖子"这件事失败
            log.warn("浏览量累加失败，本次浏览不计入：postId={}，原因：{}", postId, e.getMessage());
        }
    }

    @Override
    public long getPendingView(Long postId) {
        if (postId == null) {
            return 0L;
        }
        try {
            Object value = stringRedisTemplate.opsForHash()
                    .get(RedisConstants.VIEW_DELTA_KEY, postId.toString());
            return parseLong(value);
        } catch (Exception e) {
            log.warn("读取待回写浏览量失败，按 0 处理：postId={}，原因：{}", postId, e.getMessage());
            return 0L;
        }
    }

    @Override
    public Map<Long, Long> getPendingViews(Collection<Long> postIds) {
        if (postIds == null || postIds.isEmpty()) {
            return Collections.emptyMap();
        }
        // 去重（同一页可能有重复ID）并保持顺序，方便按下标对应返回值
        List<Long> ids = new ArrayList<>(new LinkedHashSet<>(postIds));
        List<Object> fields = new ArrayList<>(ids.size());
        for (Long id : ids) {
            fields.add(String.valueOf(id));
        }
        try {
            // 用 HMGET 只取当前页这几个ID的值。
            // 不要图省事用 HGETALL 把整个 Hash 拉回来 —— 那个大小取决于
            // "有多少帖子还没回写"，跟当前页几条数据无关，帖子一多就会拖垮列表接口
            List<Object> values = stringRedisTemplate.opsForHash()
                    .multiGet(RedisConstants.VIEW_DELTA_KEY, fields);
            Map<Long, Long> result = new HashMap<>();
            for (int i = 0; i < ids.size(); i++) {
                long delta = (values == null || i >= values.size()) ? 0L : parseLong(values.get(i));
                if (delta > 0) {
                    result.put(ids.get(i), delta);
                }
            }
            return result;
        } catch (Exception e) {
            // 取不到就按 0 处理，列表页退回显示数据库里的值即可，不影响打开页面
            log.warn("批量读取待回写浏览量失败，按 0 处理，原因：{}", e.getMessage());
            return Collections.emptyMap();
        }
    }

    @Override
    public void clearPending(Long postId) {
        if (postId == null) {
            return;
        }
        try {
            stringRedisTemplate.opsForHash()
                    .delete(RedisConstants.VIEW_DELTA_KEY, postId.toString());
        } catch (Exception e) {
            log.warn("清除待回写浏览量失败：postId={}，原因：{}", postId, e.getMessage());
        }
    }

    // ---------------------------------------------------------------- 回写侧

    /**
     * 定时回写入口
     *
     * fixedDelay 而不是 fixedRate：
     * fixedDelay = 上一次执行**结束后**再等 N 毫秒才开始下一次（任务不会叠加）
     * fixedRate  = 固定频率触发，上一次没跑完下一次已经开始（回写任务会互相打架）
     * 回写这种"跑完就行"的任务，必须用 fixedDelay
     *
     * 间隔通过配置项调整，方便演示时调小（改成 10 秒就能看到效果）
     */
    @Scheduled(fixedDelayString = "${zgcampus.view-count.flush-interval:300000}")
    public void scheduledFlush() {
        flushToDatabase();
    }

    @Override
    public int flushToDatabase() {
        // ---------- 1. 原子地把整批数据"换出"到临时 key ----------
        // 这一步是防丢数据的关键：
        // 如果先 HGETALL 拿到数据、再 DEL 删掉，那么这两步之间新来的浏览
        // 会被 DEL 一起抹掉 —— 攒了 5 分钟的数据白丢。
        // RENAME 是 Redis 的原子命令，换出之后：
        //   post:view:delta         → 新的浏览继续往这里累加
        //   post:view:delta:flushing:xxx → 本次要回写的这一批，不受新浏览影响
        String flushingKey = RedisConstants.VIEW_DELTA_KEY + ":flushing:" + UUID.randomUUID();
        try {
            if (!Boolean.TRUE.equals(stringRedisTemplate.hasKey(RedisConstants.VIEW_DELTA_KEY))) {
                return 0; // 没有待回写数据，直接结束（绝大多数情况走这里）
            }
            stringRedisTemplate.rename(RedisConstants.VIEW_DELTA_KEY, flushingKey);
        } catch (Exception e) {
            log.warn("浏览量回写：换出待回写数据失败，本次跳过，下轮重试。原因：{}", e.getMessage());
            return 0;
        }

        try {
            // ---------- 2. 读出这批增量 ----------
            Map<Object, Object> entries = stringRedisTemplate.opsForHash().entries(flushingKey);
            List<ViewDeltaDTO> deltas = new ArrayList<>(entries.size());
            entries.forEach((field, value) -> {
                long delta = parseLong(value);
                if (delta > 0) {
                    deltas.add(new ViewDeltaDTO(Long.valueOf(field.toString()), delta));
                }
            });
            if (deltas.isEmpty()) {
                stringRedisTemplate.delete(flushingKey);
                return 0;
            }

            // ---------- 3. 一条 SQL 批量累加 ----------
            // 单条 SQL 本身就是原子的，不需要额外开事务
            int rows = postMapper.batchAddViewCount(deltas);

            // ---------- 4. 数据库写成功了，才敢删临时 key ----------
            stringRedisTemplate.delete(flushingKey);
            log.info("浏览量回写完成：{} 篇帖子待更新，实际影响 {} 行", deltas.size(), rows);
            // rows 可能小于 deltas.size()：期间有帖子被删掉，SQL 里的 deleted = 0 把它排除了
            return deltas.size();
        } catch (Exception e) {
            // ---------- 5. 回写失败：把增量原路还回去，等下轮重试 ----------
            // 绝不能直接丢掉，否则这 5 分钟的浏览数据就永久没了
            log.error("浏览量回写失败，增量将还回待回写队列等待重试。原因：{}", e.getMessage(), e);
            rollbackToPending(flushingKey);
            return 0;
        }
    }

    /**
     * 回写失败后的兜底：把临时 key 里的增量加回主 key
     * 因为回写是一条 SQL 且未成功执行，不存在"写了一半"的情况，直接整批还回去即可
     */
    private void rollbackToPending(String flushingKey) {
        try {
            Map<Object, Object> entries = stringRedisTemplate.opsForHash().entries(flushingKey);
            entries.forEach((field, value) -> {
                long delta = parseLong(value);
                if (delta > 0) {
                    stringRedisTemplate.opsForHash()
                            .increment(RedisConstants.VIEW_DELTA_KEY, field.toString(), delta);
                }
            });
            stringRedisTemplate.delete(flushingKey);
        } catch (Exception e) {
            // 到这一步基本没救了：只能把 key 名字记下来，人工介入
            log.error("浏览量增量还回失败，这批数据可能丢失：key={}，原因：{}", flushingKey, e.getMessage());
        }
    }

    /**
     * Redis 里存的是字符串，统一转成数字；非法值一律按 0 处理
     */
    private long parseLong(Object value) {
        if (value == null) {
            return 0L;
        }
        try {
            return Long.parseLong(value.toString().trim());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }
}