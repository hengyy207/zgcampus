package com.zgcampus.common;

import lombok.Data;

/**
 * 统一返回结果
 * 前后端约定：{ "code": 200, "message": "success", "data": ... }
 */
@Data
public class Result<T> {

    /** 状态码：200成功，其他表示失败 */
    private int code;

    /** 提示信息 */
    private String message;

    /** 业务数据 */
    private T data;

    /** 私有构造，统一通过静态方法创建 */
    private Result() {
    }

    /** 成功（无返回数据） */
    public static <T> Result<T> success() {
        return success(null);
    }

    /** 成功（带返回数据） */
    public static <T> Result<T> success(T data) {
        Result<T> result = new Result<>();
        result.setCode(ResultCode.SUCCESS.getCode());
        result.setMessage(ResultCode.SUCCESS.getMessage());
        result.setData(data);
        return result;
    }

    /** 失败（自定义状态码和信息） */
    public static <T> Result<T> error(int code, String message) {
        Result<T> result = new Result<>();
        result.setCode(code);
        result.setMessage(message);
        return result;
    }

    /** 失败（使用 ResultCode 枚举） */
    public static <T> Result<T> error(ResultCode resultCode) {
        return error(resultCode.getCode(), resultCode.getMessage());
    }
}
