package com.zgcampus.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 操作日志注解：标在需要留痕的方法上
 *
 * 适用对象是**敏感操作**：删帖、删评论、管理员删用户……
 * 这类操作出了问题要能追溯"谁、什么时候、从哪个 IP、因为有权限吗、成功了没"。
 *
 * 普通查询接口不要标 —— 日志量会爆炸，而且没有审计价值。
 *
 * 实现见 {@link com.zgcampus.aspect.OperationLogAspect}
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface OperationLog {

    /** 操作描述，直接写进日志，例如"删除帖子" */
    String value();

    /**
     * 是否记录请求参数
     * 默认记录；如果方法参数里可能含密码之类的敏感信息，务必设为 false
     */
    boolean saveParams() default true;
}