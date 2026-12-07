package com.zgcampus.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 举报处理请求参数（管理员）
 */
@Data
public class ReportHandleDTO {

    /**
     * 处理结论：
     * - CONFIRM：举报成立 → 帖子按违规逻辑删除
     * - REJECT ：举报不成立 → 驳回举报，帖子恢复正常可见
     */
    @NotBlank(message = "处理结果不能为空")
    private String result;

    /** 处理备注（会展示在该条举报记录上，供其他管理员追溯） */
    @Size(max = 200, message = "处理备注不能超过 200 字")
    private String remark;
}
