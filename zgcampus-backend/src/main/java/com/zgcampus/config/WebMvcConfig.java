package com.zgcampus.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Paths;

/**
 * Spring MVC 配置
 * 目前只做一件事：把本地上传目录暴露成静态资源，
 * 让浏览器可以直接访问 /uploads/2026/10/20/xxx.jpg 这样的图片地址
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Value("${file.upload-dir}")
    private String uploadDir;

    @Value("${file.access-prefix}")
    private String accessPrefix;

    /**
     * 静态资源映射：访问 /uploads/** → 读取本地上传目录里的文件
     *
     * 两个必须注意的点：
     * 1. 要转成绝对路径 + URI 形式，否则 Windows 下 D:\xxx 的反斜杠会导致映射失败
     * 2. 结尾必须有 "/"：Path.toUri() 只在目录"已经存在"时才补结尾斜杠，
     *    而上传目录通常是第一次上传时才创建的（启动注册时还不存在），
     *    少了这个斜杠，Spring 会把路径当成文件而不是目录，导致所有图片都 404
     */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location = Paths.get(uploadDir).toAbsolutePath().normalize().toUri().toString();
        if (!location.endsWith("/")) {
            location += "/";
        }
        registry.addResourceHandler(accessPrefix + "/**")
                .addResourceLocations(location);
    }
}