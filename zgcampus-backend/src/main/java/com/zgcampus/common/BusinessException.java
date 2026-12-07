package com.zgcampus.common;

import lombok.Getter;

/**
 * 自定义业务异常
 * 例如：用户名已存在、只能删除自己的帖子 等业务规则校验失败时抛出
 */
@Getter
public class BusinessException extends RuntimeException {

    /** 状态码 */
    private final int code;

    public BusinessException(String message) {
        super(message);
        // 单参构造给“业务规则校验不通过”用（如用户名已存在、密码错误），
        // 这类是请求本身的问题，不能返 500，否则前端会当成系统异常
        this.code = ResultCode.BAD_REQUEST.getCode();
    }

    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
    }

    public BusinessException(ResultCode resultCode) {
        super(resultCode.getMessage());
        this.code = resultCode.getCode();
    }
}
