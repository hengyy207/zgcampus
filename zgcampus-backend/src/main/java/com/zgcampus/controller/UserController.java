package com.zgcampus.controller;

import com.zgcampus.annotation.RateLimit;
import com.zgcampus.annotation.RateLimitType;
import com.zgcampus.common.Result;
import com.zgcampus.security.JwtAuthenticationFilter;
import com.zgcampus.security.SecurityUtils;
import com.zgcampus.service.AuthTokenService;
import com.zgcampus.dto.LoginDTO;
import com.zgcampus.dto.RegisterDTO;
import com.zgcampus.dto.UserUpdateDTO;
import com.zgcampus.service.UserService;
import com.zgcampus.vo.LoginVO;
import com.zgcampus.vo.UserVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 用户接口
 */
@Tag(name = "用户模块", description = "注册、登录、个人信息")
@RestController
@RequestMapping("/user")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final AuthTokenService authTokenService;

    @Operation(summary = "用户注册")
    @PostMapping("/register")
    // 注册接口按 IP 限流：5 分钟内最多注册 5 个账号（防批量刷号）
    @RateLimit(type = RateLimitType.IP, limit = 5, window = 300, message = "注册过于频繁，请稍后再试")
    public Result<Void> register(@Valid @RequestBody RegisterDTO dto) {
        userService.register(dto);
        return Result.success();
    }

    @Operation(summary = "用户登录，返回 JWT Token")
    @PostMapping("/login")
    // 登录接口按 IP 限流：1 分钟内最多尝试 10 次（防密码暴力破解）
    @RateLimit(type = RateLimitType.IP, limit = 10, window = 60, message = "登录过于频繁，请稍后再试")
    public Result<LoginVO> login(@Valid @RequestBody LoginDTO dto) {
        return Result.success(userService.login(dto));
    }

    @Operation(summary = "获取当前登录用户信息")
    @GetMapping("/info")
    public Result<UserVO> getUserInfo() {
        return Result.success(userService.getCurrentUserInfo());
    }

    @Operation(summary = "修改个人信息（头像、性别）")
    @PutMapping("/info")
    public Result<Void> updateUserInfo(@Valid @RequestBody UserUpdateDTO dto) {
        userService.updateCurrentUser(dto);
        return Result.success();
    }

    @Operation(summary = "退出登录（让当前 Token 立即失效）")
    @PostMapping("/logout")
    public Result<Void> logout(HttpServletRequest request) {
        // jti 是过滤器认证成功时挂到请求上的；拿不到说明这个 Token 本来就是无效的
        String jti = (String) request.getAttribute(JwtAuthenticationFilter.JWT_JTI_ATTRIBUTE);
        authTokenService.remove(SecurityUtils.getUserId(), jti);
        return Result.success();
    }
}
