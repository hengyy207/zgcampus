package com.zgcampus.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 发布帖子请求参数
 */
@Data
public class PostCreateDTO {

    /** 标题 */
    @NotBlank(message = "标题不能为空")
    @Size(max = 100, message = "标题不能超过100个字符")
    private String title;

    /** 内容 */
    @NotBlank(message = "内容不能为空")
    private String content;

    /** 分类ID */
    @NotNull(message = "请选择分类")
    private Long categoryId;

    /** 配图URL列表（可选，先调上传接口拿到 URL 再提交，最多9张） */
    @Size(max = 9, message = "最多上传9张图片")
    private List<String> images;
}
