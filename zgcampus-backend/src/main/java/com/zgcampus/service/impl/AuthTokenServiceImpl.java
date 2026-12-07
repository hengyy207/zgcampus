package com.zgcampus.service.impl;

import com.zgcampus.common.RedisConstants;
import com.zgcampus.security.JwtUtils;
import com.zgcampus.service.AuthTokenService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.concurrent.TimeUnit;

/**
 * 登录状态（Token 白名单）实现
 *
 * Redis 结构：Set
 *   key    : login:user:{userId}
 *   member : 该用户所有有效 Token 的 jti
 *
 * 为什么用 Set 而不是一个一个 String key：
 * 1. "踢人"只需要 DEL 一个 key，不用先扫出所有 key 再逐个删
 * 2. "当前有几个设备在线"就是 SCARD，一条命令
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthTokenServiceImpl implements AuthTokenService {

    private final StringRedisTemplate stringRedisTemplate;
    private final JwtUtils jwtUtils;

    private String keyOf(Long userId) {
        return RedisConstants.LOGIN_USER_TOKENS_KEY + userId;
    }

    @Override
    public void register(Long userId, String jti) {
        if (userId == null || !StringUtils.hasText(jti)) {
            return;
        }
        String key = keyOf(userId);
        try {
            stringRedisTemplate.opsForSet().add(key, jti);
            // 过期时间设成 Token 的有效期：
            // Token 都过期了，白名单里留着这个编号也没意义，交给 Redis 自动清理。
            // 注意是"刷新"而不是"设置"——活跃用户每次续期都会把整个集合的有效期往后推，
            // 所以不会出现"Token 还没过期，白名单先过期"导致用户被误登出的情况。
            stringRedisTemplate.expire(key, jwtUtils.getExpirationMillis(), TimeUnit.MILLISECONDS);
        } catch (Exception e) {
            // 写失败只是"这个 Token 无法被撤销"，不影响用户正常使用（fail-open）
            log.error("登记登录白名单失败：userId={}，原因：{}", userId, e.getMessage());
        }
    }

    @Override
    public boolean isValid(Long userId, String jti) {
        if (userId == null || !StringUtils.hasText(jti)) {
            // 老版本签发、不带 jti 的 Token 一律当作失效，升级后需要重新登录一次
            return false;
        }
        try {
            return Boolean.TRUE.equals(
                    stringRedisTemplate.opsForSet().isMember(keyOf(userId), jti));
        } catch (Exception e) {
            // 【取舍】Redis 挂了就放行。
            // 理由：Token 的签名在过滤器里已经校验过了，"是不是我们签发的"是确定的；
            // 这里失守只影响"能不能撤销"，不影响"是不是本人在用"。
            // 如果选择拒绝（fail-close），Redis 抖一下就会把全站用户踢下线。
            log.error("白名单校验失败，放行（fail-open）：userId={}，原因：{}", userId, e.getMessage());
            return true;
        }
    }

    @Override
    public void remove(Long userId, String jti) {
        if (userId == null || !StringUtils.hasText(jti)) {
            return;
        }
        try {
            stringRedisTemplate.opsForSet().remove(keyOf(userId), jti);
        } catch (Exception e) {
            log.error("登出移除白名单失败：userId={}，原因：{}", userId, e.getMessage());
        }
    }

    @Override
    public void removeAll(Long userId) {
        if (userId == null) {
            return;
        }
        try {
            // 一条 DEL 就把该用户所有设备的 Token 全部作废
            stringRedisTemplate.delete(keyOf(userId));
        } catch (Exception e) {
            log.error("踢人失败：userId={}，原因：{}", userId, e.getMessage());
        }
    }

    @Override
    public long countSessions(Long userId) {
        if (userId == null) {
            return 0L;
        }
        try {
            Long size = stringRedisTemplate.opsForSet().size(keyOf(userId));
            return size == null ? 0L : size;
        } catch (Exception e) {
            return 0L;
        }
    }
}