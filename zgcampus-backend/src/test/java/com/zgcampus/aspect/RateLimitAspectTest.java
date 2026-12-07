package com.zgcampus.aspect;

import com.zgcampus.annotation.RateLimit;
import com.zgcampus.annotation.RateLimitType;
import com.zgcampus.common.BusinessException;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 限流切面单元测试
 *
 * 切面本身不依赖 Spring 容器，可以直接 new 出来测：
 * 把 ProceedingJoinPoint 和 Redis 都 Mock 掉，就能精确验证"放行 / 拒绝"两条分支。
 */
@ExtendWith(MockitoExtension.class)
class RateLimitAspectTest {

    @Mock
    private StringRedisTemplate stringRedisTemplate;

    @Mock
    private ProceedingJoinPoint joinPoint;

    @InjectMocks
    private RateLimitAspect rateLimitAspect;

    private RateLimit annotation;

    /** 借这个方法的注解，拿到一个真实的 @RateLimit 实例 */
    @RateLimit(type = RateLimitType.IP, limit = 10, window = 60, message = "操作太频繁了")
    private void sampleMethod() {
        // 只是用来挂注解，不会被执行
    }

    @BeforeEach
    void setUp() throws NoSuchMethodException {
        annotation = RateLimitAspectTest.class
                .getDeclaredMethod("sampleMethod")
                .getAnnotation(RateLimit.class);

        // 切面拼 key 时会用到方法签名
        MethodSignature signature = org.mockito.Mockito.mock(MethodSignature.class);
        lenient().when(joinPoint.getSignature()).thenReturn(signature);
        lenient().when(signature.getDeclaringType()).thenReturn(RateLimitAspectTest.class);
        lenient().when(signature.getName()).thenReturn("sampleMethod");
    }

    /** 让 Lua 脚本返回指定结果：1 = 放行，0 = 拒绝 */
    private void stubScriptResult(long value) {
        when(stringRedisTemplate.execute(any(RedisScript.class), anyList(),
                any(), any(), any(), any())).thenReturn(value);
    }

    @Test
    @DisplayName("配额够：放行，并且真的执行了业务方法")
    void allowWhenUnderLimit() throws Throwable {
        stubScriptResult(1L);
        when(joinPoint.proceed()).thenReturn("业务结果");

        Object result = rateLimitAspect.around(joinPoint, annotation);

        assertThat(result).isEqualTo("业务结果");
        verify(joinPoint).proceed();
    }

    @Test
    @DisplayName("超出配额：抛 429 业务异常，业务方法一次都不执行")
    void rejectWhenOverLimit() throws Throwable {
        stubScriptResult(0L);

        assertThatThrownBy(() -> rateLimitAspect.around(joinPoint, annotation))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("操作太频繁");

        // 【关键】被限流时业务方法不能被执行，否则限流形同虚设
        verify(joinPoint, never()).proceed();
    }

    @Test
    @DisplayName("Redis 故障时放行（fail-open）：限流是保护措施，不能变成单点故障")
    void failOpenWhenRedisIsDown() throws Throwable {
        when(stringRedisTemplate.execute(any(RedisScript.class), anyList(),
                any(), any(), any(), any()))
                .thenThrow(new RuntimeException("Redis connection refused"));
        when(joinPoint.proceed()).thenReturn("业务结果");

        Object result = rateLimitAspect.around(joinPoint, annotation);

        assertThat(result).isEqualTo("业务结果");
    }
}