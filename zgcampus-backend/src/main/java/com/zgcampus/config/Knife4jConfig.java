package com.zgcampus.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Knife4j 接口文档配置
 * 启动后访问：http://localhost:8080/doc.html
 */
@Configuration
public class Knife4jConfig {

    /** 认证方案名称，与 components.securitySchemes 的 key 对应 */
    private static final String SECURITY_SCHEME_NAME = "bearerAuth";

    @Bean
    public OpenAPI customOpenAPI() {
        return new OpenAPI().info(new Info()
                .title("ZGcampus 校园论坛系统 API")
                .version("1.0.0")
                .description("校园论坛系统后端接口文档。先调 /user/login 取到 data.token，"
                        + "点右上角 Authorize 只粘贴 token 本体（不要手填 Bearer 前缀），"
                        + "文档会自动组装成 Authorization: Bearer token，之后所有接口都会带上。"))
                // 声明 JWT 认证方案，文档上才会出现 Authorize 按钮（type=http + scheme=bearer
                // 时 swagger-ui 会自动给输入值补 "Bearer " 前缀，与 jwt.prefix 配置正好对齐）
                .components(new Components().addSecuritySchemes(SECURITY_SCHEME_NAME,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("登录接口返回的 JWT Token")))
                // 全局默认要求该认证：需要登录的接口不用逐个标注，
                // 注册/登录这类匿名接口带上 token 也不影响调用
                .addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME_NAME));
    }
}
