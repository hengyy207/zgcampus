package com.zgcampus.service.impl;

import com.zgcampus.common.RedisConstants;
import com.zgcampus.security.JwtUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 登录白名单单元测试
 *
 * 用一个 Mock 的 StringRedisTemplate 顶替真 Redis：
 * 单元测试不该依赖外部中间件，否则 CI 上没装 Redis 就跑不了。
 * 真正"和 Redis 配合得好不好"由集成测试/冒烟测试负责。
 */
@ExtendWith(MockitoExtension.class)
class AuthTokenServiceImplTest {

    private static final String KEY = RedisConstants.LOGIN_USER_TOKENS_KEY + "7";

    @Mock
    private StringRedisTemplate stringRedisTemplate;

    @Mock
    private SetOperations<String, String> setOperations;

    @Mock
    private JwtUtils jwtUtils;

    @InjectMocks
    private AuthTokenServiceImpl authTokenService;

    @BeforeEach
    void setUp() {
        // lenient：不是每个测试都会用到这些桩，避免 Mockito 严格模式报"多余的桩"
        lenient().when(stringRedisTemplate.opsForSet()).thenReturn(setOperations);
        lenient().when(jwtUtils.getExpirationMillis()).thenReturn(86400000L);
    }

    @Test
    @DisplayName("登录登记：把 jti 加进 Set，并把整个 key 的过期时间设成 Token 有效期")
    void registerAddsJtiAndSetsTtl() {
        authTokenService.register(7L, "jti-1");

        verify(setOperations).add(KEY, "jti-1");
        verify(stringRedisTemplate).expire(KEY, 86400000L, TimeUnit.MILLISECONDS);
    }

    @Test
    @DisplayName("白名单里有这个 jti → 校验通过")
    void isValidWhenJtiExists() {
        when(setOperations.isMember(KEY, "jti-1")).thenReturn(true);

        assertThat(authTokenService.isValid(7L, "jti-1")).isTrue();
    }

    @Test
    @DisplayName("白名单里没有这个 jti（已登出 / 被踢）→ 校验失败")
    void invalidWhenJtiMissing() {
        when(setOperations.isMember(KEY, "jti-1")).thenReturn(false);

        assertThat(authTokenService.isValid(7L, "jti-1")).isFalse();
    }

    @Test
    @DisplayName("没有 jti 的老 Token 一律失效")
    void invalidWithoutJti() {
        // 注意：这里没有为 opsForSet 打桩，如果代码真的去查 Redis，严格模式会报错，
        // 正好能证明"没有 jti 时压根不该访问 Redis"
        assertThat(authTokenService.isValid(7L, null)).isFalse();
        assertThat(authTokenService.isValid(7L, "")).isFalse();
    }

    @Test
    @DisplayName("Redis 异常时放行（fail-open）：签名已验证过，不能因为缓存故障踢光所有人")
    void failOpenWhenRedisIsDown() {
        when(setOperations.isMember(anyString(), anyString()))
                .thenThrow(new RuntimeException("Redis connection refused"));

        assertThat(authTokenService.isValid(7L, "jti-1")).isTrue();
    }

    @Test
    @DisplayName("踢人：一条 DEL 删掉整个 Set")
    void removeAllDeletesKey() {
        authTokenService.removeAll(7L);

        verify(stringRedisTemplate).delete(KEY);
    }
}