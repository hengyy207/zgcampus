package com.zgcampus.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zgcampus.common.Result;
import com.zgcampus.common.ResultCode;
import com.zgcampus.security.JwtAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * Spring Security 配置
 * 核心思路：无状态（不用Session），全部靠 JWT 过滤器认证
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity // 开启 @PreAuthorize 注解权限控制
@RequiredArgsConstructor
public class SecurityConfig {

    private final ObjectMapper objectMapper;

    /**
     * 密码加密器：使用 BCrypt（不可逆加密，数据库不存明文密码）
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * 安全过滤器链配置
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   JwtAuthenticationFilter jwtAuthenticationFilter) throws Exception {
        http
            // 关闭 CSRF（前后端分离用 JWT，不需要）
            .csrf(AbstractHttpConfigurer::disable)
            // 开启跨域
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            // 无状态，不使用 Session
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            // 接口权限规则（**顺序敏感**：Spring Security 按声明顺序匹配，第一条命中即生效）
            .authorizeHttpRequests(auth -> auth
                // 1. 注册 / 登录接口允许匿名访问
                .requestMatchers("/user/register", "/user/login").permitAll()
                // 2. 接口文档（Knife4j / OpenAPI）
                .requestMatchers("/doc.html", "/v3/api-docs/**", "/swagger-ui/**",
                        "/webjars/**", "/favicon.ico").permitAll()
                // 3. "我的帖子""我的评论"必须先登录，且**必须排在下面的 GET 通配之前**，
                //    否则会被 /post/**、/comment/** 的 permitAll 抢先匹配，
                //    结果 SecurityUtils.getUserId() 在未登录时抛异常 → 500 而不是 401
                .requestMatchers(HttpMethod.GET, "/post/my", "/comment/my").authenticated()
                // 4. 帖子/评论/分类/点赞状态的查询接口允许匿名访问（游客可浏览，
                //    未登录时 LikeService 按 liked = false 返回）
                .requestMatchers(HttpMethod.GET,
                        "/post/**", "/comment/**", "/category/**", "/like/**").permitAll()
                // 5. 上传的图片允许匿名访问（否则未登录用户看不到帖子配图）
                .requestMatchers(HttpMethod.GET, "/uploads/**").permitAll()
                // 6. 后台管理接口需要管理员角色
                .requestMatchers("/admin/**").hasRole("ADMIN")
                // 7. 其他接口都需要登录
                .anyRequest().authenticated()
            )
            // 把 JWT 过滤器加到用户名密码认证过滤器之前
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
            // 未登录 / 无权限 时返回统一 JSON 格式（而不是默认登录页）
            .exceptionHandling(exception -> exception
                .authenticationEntryPoint((request, response, authException) ->
                    writeJson(response, ResultCode.UNAUTHORIZED))
                .accessDeniedHandler((request, response, accessDeniedException) ->
                    writeJson(response, ResultCode.FORBIDDEN))
            );
        return http.build();
    }

    /**
     * 未登录/无权限时输出统一 JSON：{ "code": 401, "message": "..." }
     */
    private void writeJson(jakarta.servlet.http.HttpServletResponse response, ResultCode resultCode)
            throws java.io.IOException {
        response.setStatus(200);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(Result.error(resultCode)));
    }

    /**
     * 跨域配置：允许前端开发服务器访问
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(List.of("*"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        // 跨域下浏览器默认只让 JS 读 6 个"安全"响应头（Content-Type 等），
        // 自定义头必须显式暴露，否则前端拿不到 Token 续期的 X-Refresh-Token，
        // 表现就是"续期明明发了，前端却一直用旧 Token 直到过期被登出"
        config.setExposedHeaders(List.of(JwtAuthenticationFilter.RENEW_HEADER));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
