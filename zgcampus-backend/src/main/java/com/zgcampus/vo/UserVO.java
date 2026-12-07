package com.zgcampus.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户信息返回数据（不包含密码等敏感字段）
 */
@Data
public class UserVO {

    /** 用户ID */
    private Long id;

    /** 用户名 */
    private String username;

    /** 头像URL */
    private String avatar;

    /** 性别：0未知 1男 2女 */
    private Integer gender;

    /** 角色：USER / ADMIN */
    private String role;

    /** 注册时间 */
    private LocalDateTime createTime;
}
