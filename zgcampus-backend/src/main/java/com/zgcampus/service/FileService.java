package com.zgcampus.service;

import org.springframework.web.multipart.MultipartFile;

/**
 * 文件服务接口
 */
public interface FileService {

    /**
     * 上传图片
     *
     * @param file 前端上传的图片文件
     * @return 可访问的图片 URL（如 /uploads/2026/10/20/xxx.jpg）
     */
    String uploadImage(MultipartFile file);
}