package com.zgcampus.common;

import lombok.Getter;

/**
 * 状态码枚举
 */
@Getter
public enum ResultCode {

    SUCCESS(200, "success"),
    BAD_REQUEST(400, "参数错误"),
    UNAUTHORIZED(401, "未登录或登录已过期"),
    FORBIDDEN(403, "没有权限"),
    NOT_FOUND(404, "资源不存在"),
    /** 请求过于频繁（HTTP 429 Too Many Requests，限流专用） */
    TOO_MANY_REQUESTS(429, "请求过于频繁，请稍后再试"),
    ERROR(500, "系统异常");

    /** 状态码 */
    private final int code;

    /** 提示信息 */
    private final String message;

    ResultCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
