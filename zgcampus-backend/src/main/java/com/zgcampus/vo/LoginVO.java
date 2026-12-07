package com.zgcampus.vo;

import lombok.Data;

/**
 * 登录成功返回数据
 */
@Data
public class LoginVO {

    /** JWT Token，后续请求放在请求头 Authorization: Bearer token */
    private String token;

    /** 当前用户信息 */
    private UserVO user;
}
