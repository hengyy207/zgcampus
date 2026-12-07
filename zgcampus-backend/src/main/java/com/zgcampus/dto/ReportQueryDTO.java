package com.zgcampus.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 后台举报列表查询参数
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ReportQueryDTO extends PageQueryDTO {

    /**
     * 处理状态过滤：0 待处理 / 1 举报成立 / 2 举报不成立
     * 用包装类型 Integer 而不是 int：null 才有"不过滤"的语义，
     * 用 int 无法区分"没传"和"传了 0"
     */
    private Integer status;
}
