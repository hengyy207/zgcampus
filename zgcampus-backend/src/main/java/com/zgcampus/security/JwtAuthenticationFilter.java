package com.zgcampus.security;

import com.zgcampus.entity.User;
import com.zgcampus.service.AuthTokenService;
import com.zgcampus.service.UserService;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * JWT 认证过滤器
 * 每次请求都会经过：解析请求头中的 Token → 校验 → 把用户信息放入 Security 上下文
 *
 * ⑪ 之后多做了两件事：
 * 1. 白名单校验（让 Token 可以被撤销）
 * 2. 快过期时自动续期（活跃用户不会突然被登出）
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    /** 把当前请求的 jti 放进去，登出接口要拿它删白名单（Security 上下文里只放了用户实体） */
    public static final String JWT_JTI_ATTRIBUTE = "zgcampus.jwt.jti";

    /** 续期后的新 Token 通过这个响应头返回给前端 */
    public static final String RENEW_HEADER = "X-Refresh-Token";

    private final JwtUtils jwtUtils;
    private final UserService userService;
    private final AuthTokenService authTokenService;

    @Value("${jwt.header}")
    private String header;

    @Value("${jwt.prefix}")
    private String prefix;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        // 1. 从请求头取出 Token，格式：Authorization: Bearer xxxxx
        String authHeader = request.getHeader(header);
        if (StringUtils.hasText(authHeader) && authHeader.startsWith(prefix)) {
            authenticate(authHeader.substring(prefix.length()), request, response);
        }

        // 2. 放行，继续后续过滤器链
        //    认证没成功也不在这里返回 401：游客接口（看帖子）本来就不需要登录，
        //    真要拦的由 SecurityConfig 的 authorizeHttpRequests 去拦
        filterChain.doFilter(request, response);
    }

    private void authenticate(String token, HttpServletRequest request, HttpServletResponse response) {
        // 1. 校验签名和过期时间
        Claims claims = jwtUtils.parseClaims(token);
        if (claims == null) {
            return;   // 篡改或已过期，当作未登录
        }
        Long userId;
        try {
            userId = Long.parseLong(claims.getSubject());
        } catch (NumberFormatException e) {
            return;
        }
        String jti = claims.getId();

        // 2. 白名单校验：签名对只说明"是我们签发的"，不代表"还没被撤销"
        //    用户登出或被踢之后，jti 已经从白名单移除，这里就过不去了
        if (!authTokenService.isValid(userId, jti)) {
            return;
        }
        if (SecurityContextHolder.getContext().getAuthentication() != null) {
            return;   // 已经认证过了（同一个请求里重复进入），不再处理
        }

        // 3. 查数据库确认用户仍然存在（防止已删除用户继续访问）
        User user = userService.getById(userId);
        if (user == null) {
            return;
        }

        // 4. 认证通过，把用户实体放进 Security 上下文，后续可直接获取
        //    角色要包装成 ROLE_ 前缀的权限标识，否则 hasRole("ADMIN") 鉴权会失败
        var authorities = List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole()));
        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(user, null, authorities);
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(authentication);

        // 5. 把 jti 挂到请求上，登出接口要用
        request.setAttribute(JWT_JTI_ATTRIBUTE, jti);

        // 6. 快过期了就续期
        maybeRenew(userId, claims, response);
    }

    /**
     * 滑动续期：Token 剩余有效期不足 1/4 时，签发一个新的，通过响应头带给前端
     *
     * 为什么不是每个请求都换：那样白名单里的 jti 会疯狂增长，
     * 而且前端 localStorage 每次要写，纯属浪费。
     *
     * 为什么旧 Token 不立即作废：万一这次响应客户端没收到（断网、闪退），
     * 用户手里的还是旧 Token。留着它自然过期（最多再撑 1/4 个有效期），
     * 用户不会因为一次网络抖动就被踢下线。
     */
    private void maybeRenew(Long userId, Claims claims, HttpServletResponse response) {
        long remaining = claims.getExpiration().getTime() - System.currentTimeMillis();
        if (remaining > jwtUtils.getExpirationMillis() / 4) {
            return;
        }
        try {
            JwtUtils.IssuedToken renewed = jwtUtils.issue(userId);
            authTokenService.register(userId, renewed.jti());
            response.setHeader(RENEW_HEADER, renewed.token());
            log.debug("Token 即将过期，已续期：userId={}", userId);
        } catch (Exception e) {
            // 续期失败不影响本次请求，用户下次请求还会再试
            log.warn("Token 续期失败：userId={}，原因：{}", userId, e.getMessage());
        }
    }
}