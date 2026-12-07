package com.zgcampus.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 修改个人信息请求参数
 */
@Data
public class UserUpdateDTO {

    /** 头像URL */
    @Size(max = 255, message = "头像地址长度不能超过255个字符")
    private String avatar;

    /** 性别：0未知 1男 2女 */
    @Min(value = 0, message = "性别取值不合法")
    @Max(value = 2, message = "性别取值不合法")
    private Integer gender;
}
