package com.zgcampus.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 接口限流注解
 *
 * 用法：直接标在 Controller 方法上即可，不用改业务代码
 * <pre>
 *   &#64;RateLimit(type = RateLimitType.IP, limit = 10, window = 60, message = "登录过于频繁")
 *   &#64;PostMapping("/login")
 *   public Result&lt;LoginVO&gt; login(...) { ... }
 * </pre>
 *
 * 真正的拦截逻辑在 {@link com.zgcampus.aspect.RateLimitAspect} 里，
 * 靠 AOP 环绕通知实现 —— 业务代码完全不需要知道限流的存在，
 * 这就是「横切关注点」该有的样子（和日志、事务、权限是同一类需求）。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RateLimit {

    /** 限流维度：按 IP 还是按登录用户 */
    RateLimitType type() default RateLimitType.IP;

    /** 时间窗口内允许的最大请求次数 */
    int limit() default 10;

    /** 时间窗口长度（秒） */
    int window() default 60;

    /** 被限流时返回给前端的提示语 */
    String message() default "操作太频繁，请稍后再试";

    /**
     * key 前缀，用于区分不同接口的计数
     * 不填则自动使用「类名.方法名」，一般不用管
     */
    String prefix() default "";
}