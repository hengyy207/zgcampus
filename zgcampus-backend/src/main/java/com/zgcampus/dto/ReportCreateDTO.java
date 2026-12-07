package com.zgcampus.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 举报请求参数
 */
@Data
public class ReportCreateDTO {

    /** 被举报的帖子ID */
    @NotNull(message = "帖子ID不能为空")
    private Long postId;

    /**
     * 举报理由：SPAM / ABUSE / PORN / ILLEGAL / OTHER
     * 用字符串接收而不是直接声明成枚举：枚举反序列化失败时 Spring 抛的是
     * HttpMessageNotReadableException，报错信息对前端很不友好（一堆 Jackson 堆栈）；
     * 收成字符串后由 Service 校验并返回统一的业务错误码，前端能直接展示。
     */
    @NotBlank(message = "请选择举报理由")
    private String reason;

    /** 补充说明（可选） */
    @Size(max = 200, message = "补充说明不能超过 200 字")
    private String detail;
}
