package com.zgcampus.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 后台用户管理分页查询参数
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class AdminUserQueryDTO extends PageQueryDTO {

    /** 用户名（可选，模糊搜索） */
    private String username;
}
