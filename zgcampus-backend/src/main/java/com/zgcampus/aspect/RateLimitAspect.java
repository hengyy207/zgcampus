package com.zgcampus.aspect;

import com.zgcampus.annotation.RateLimit;
import com.zgcampus.annotation.RateLimitType;
import com.zgcampus.common.BusinessException;
import com.zgcampus.common.RedisConstants;
import com.zgcampus.common.ResultCode;
import com.zgcampus.entity.User;
import com.zgcampus.security.SecurityUtils;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * 限流切面
 *
 * 为什么用 AOP 而不是在每个接口里手写限流代码：
 * 限流是「横切关注点」—— 它和业务逻辑没有关系，但很多接口都需要。
 * 手写的话，每个方法开头都要来一段判断 + 抛异常，业务代码被淹没；
 * 标个注解交给切面，业务方法里一行都不会多。
 *
 * 这和 @Transactional、@PreAuthorize 是同一个思路。
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class RateLimitAspect {

    /**
     * 限流脚本：从 classpath 的 lua 目录加载
     * 放独立 .lua 文件而不是塞进 Java 字符串里，是为了能正常高亮、单独修改、
     * 也方便以后用 redis-cli 直接调试同一份脚本
     */
    private static final DefaultRedisScript<Long> RATE_LIMIT_SCRIPT = new DefaultRedisScript<>();

    static {
        RATE_LIMIT_SCRIPT.setLocation(new ClassPathResource("lua/rate_limit.lua"));
        RATE_LIMIT_SCRIPT.setResultType(Long.class);
    }

    private final StringRedisTemplate stringRedisTemplate;

    @Around("@annotation(rateLimit)")
    public Object around(ProceedingJoinPoint joinPoint, RateLimit rateLimit) throws Throwable {
        String key = buildKey(joinPoint, rateLimit);

        if (!tryAcquire(key, rateLimit)) {
            log.warn("触发限流：key={}，限制={}次/{}秒", key, rateLimit.limit(), rateLimit.window());
            // 抛业务异常，走全局异常处理器统一返回 {code:429, message:"..."}
            throw new BusinessException(ResultCode.TOO_MANY_REQUESTS.getCode(), rateLimit.message());
        }

        return joinPoint.proceed();
    }

    /**
     * 向 Redis 申请一次配额
     *
     * @return true 放行，false 拒绝
     */
    private boolean tryAcquire(String key, RateLimit rateLimit) {
        long now = System.currentTimeMillis();
        long windowMillis = rateLimit.window() * 1000L;
        // member 必须唯一：同一毫秒内的多个请求不能互相覆盖，否则 ZSet 会把它们算成一次
        String member = now + ":" + UUID.randomUUID();

        List<String> keys = Collections.singletonList(key);
        try {
            Long allowed = stringRedisTemplate.execute(
                    RATE_LIMIT_SCRIPT, keys,
                    String.valueOf(now),
                    String.valueOf(windowMillis),
                    String.valueOf(rateLimit.limit()),
                    member);
            return allowed != null && allowed == 1L;
        } catch (Exception e) {
            // 【重要】Redis 挂了怎么办？这里选择「放行」而不是「拒绝」。
            // 限流是**保护措施**，不是业务功能。Redis 一挂就把全站接口全部拒绝，
            // 等于把一个缓存故障升级成了整站不可用 —— 这叫「fail-open」。
            // 代价是故障期间限流失效（可能被刷），这个取舍对论坛这种业务是合理的；
            // 如果是支付类接口，那就该反过来选「fail-close」。
            log.error("限流脚本执行失败，本次放行（fail-open）：{}，原因：{}", key, e.getMessage());
            return true;
        }
    }

    /**
     * 组装限流 key：前缀 + 维度标识
     * 形如 rate:limit:UserController.login:ip:127.0.0.1
     */
    private String buildKey(ProceedingJoinPoint joinPoint, RateLimit rateLimit) {
        // 没手写 prefix 就用「类名.方法名」，天然把不同接口的计数隔开
        String prefix = StringUtils.hasText(rateLimit.prefix())
                ? rateLimit.prefix()
                : joinPoint.getSignature().getDeclaringType().getSimpleName()
                + "." + joinPoint.getSignature().getName();

        return RedisConstants.RATE_LIMIT_KEY + prefix + ":" + buildDimension(rateLimit.type());
    }

    /**
     * 组装限流维度的标识：ip:1.2.3.4 或 user:7
     */
    private String buildDimension(RateLimitType type) {
        if (type == RateLimitType.USER) {
            User user = SecurityUtils.getCurrentUserOrNull();
            if (user != null) {
                return "user:" + user.getId();
            }
            // 没登录却标了 USER 维度（配置写错了）：退化成按 IP 限流，总比不限流强
            log.warn("接口标注了 USER 维度限流但当前未登录，降级为按 IP 限流");
        }
        return "ip:" + getClientIp();
    }

    /**
     * 取客户端 IP
     *
     * 注意这里**没有**去解析 X-Forwarded-For 请求头。
     * 原因：XFF 是客户端可以随意伪造的，直接采信等于给攻击者一把万能钥匙 ——
     * 他每次换一个假 IP，限流就完全失效了。
     *
     * 如果以后部署到 Nginx 后面，remoteAddr 会变成 Nginx 的 IP，
     * 那时应该开启 Spring 的 forward-headers 策略、只在**可信代理**上加白名单来取真实 IP，
     * 而不是无条件相信这个请求头。
     */
    private String getClientIp() {
        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            return "unknown";
        }
        HttpServletRequest request = attributes.getRequest();
        String ip = request.getRemoteAddr();
        // 本机访问时 IPv6 写法会变成 0:0:0:0:0:0:0:1，统一成 127.0.0.1 方便看日志
        return "0:0:0:0:0:0:0:1".equals(ip) ? "127.0.0.1" : ip;
    }
}