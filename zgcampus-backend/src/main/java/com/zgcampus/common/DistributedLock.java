package com.zgcampus.common;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Collections;
import java.util.UUID;

/**
 * 简易分布式锁（基于 Redis 的 SET NX PX）
 *
 * 为什么叫"分布式"：锁存在于 Redis 里，而不是 JVM 内存里。
 * 如果用 synchronized 或 ReentrantLock，只在**单个进程内**互斥；
 * 一旦部署两个实例，两个 JVM 各锁各的，等于没锁。
 * Redis 是所有实例共享的，所以放在 Redis 里的锁才是全局互斥的。
 *
 * 加锁只用了 Redis 的一条命令：
 *   SET key token NX PX 10000
 *   NX = 只有 key 不存在时才设置成功（保证只有一个线程能拿到）
 *   PX = 毫秒级过期时间（保证持锁线程崩了锁也能自动释放，不会永久死锁）
 * 一条命令同时满足"互斥"和"防死锁"，这是 Redis 做锁的标准姿势。
 *
 * 注意：这里没有做"锁续期（看门狗）"和"可重入"。业务上够用，
 * 生产项目直接换 Redisson（RLock 自带看门狗续期、可重入、公平锁），
 * 没必要自己造完整轮子。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DistributedLock {

    /**
     * 释放锁的 Lua 脚本：先判断锁是不是自己的，再删除
     *
     * 为什么必须用 Lua 而不能直接 delete：
     * 设想 A 拿到锁（TTL 10 秒），但业务卡了 12 秒，锁到期被 Redis 自动释放，
     * 此时 B 拿到了同一把锁。A 恢复后执行 delete —— 把【B 的锁】删掉了。
     * 于是 C 又能拿到锁，B 和 C 同时执行，锁形同虚设。
     *
     * 解决办法是"只删自己加的锁"：value 存一个 UUID 作为持有者标识，删除前比对。
     * 但"比对"和"删除"是两步，中间同样可能被别人插队，
     * 所以只能放进 Lua 脚本里 —— Redis 执行 Lua 是原子的，中间不会被打断。
     */
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then "
                    + "return redis.call('del', KEYS[1]) "
                    + "else return 0 end",
            Long.class);

    private final StringRedisTemplate stringRedisTemplate;

    /**
     * 尝试加锁（不阻塞等待）
     *
     * @param key 锁的 key
     * @param ttl 锁的自动过期时间，必须比正常业务耗时长，又不能太长（挂了要等很久才释放）
     * @return 加锁成功返回持有者标识（解锁时要用），失败返回 null
     */
    public String tryLock(String key, Duration ttl) {
        String token = UUID.randomUUID().toString();
        try {
            Boolean ok = stringRedisTemplate.opsForValue().setIfAbsent(key, token, ttl);
            return Boolean.TRUE.equals(ok) ? token : null;
        } catch (Exception e) {
            // Redis 挂了：返回 null，由调用方降级为"不加锁直接执行"，
            // 宁可短时间失去互斥，也不能让整个接口报错
            log.warn("加锁失败（Redis 异常），本次将降级为不加锁执行：{}，原因：{}", key, e.getMessage());
            return null;
        }
    }

    /**
     * 释放锁：只有持有者才能释放（靠 token 比对）
     */
    public void unlock(String key, String token) {
        if (token == null) {
            return;
        }
        try {
            stringRedisTemplate.execute(UNLOCK_SCRIPT, Collections.singletonList(key), token);
        } catch (Exception e) {
            // 释放失败也没关系：锁有 TTL，最多等到过期自动释放
            log.warn("释放锁失败，等待 TTL 自动过期：{}，原因：{}", key, e.getMessage());
        }
    }
}