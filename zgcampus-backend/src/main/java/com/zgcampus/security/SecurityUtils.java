package com.zgcampus.security;

import com.zgcampus.common.BusinessException;
import com.zgcampus.common.ResultCode;
import com.zgcampus.entity.User;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Security 工具类
 * Controller 中直接调用 SecurityUtils.getUserId() 获取当前登录用户
 */
public class SecurityUtils {

    /**
     * 获取当前登录用户实体（由 JwtAuthenticationFilter 放入上下文）
     */
    public static User getCurrentUser() {
        User user = getCurrentUserOrNull();
        if (user == null) {
            // 走到这里说明接口没有放行配置错误，或未登录访问了需要登录的接口
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }
        return user;
    }

    /**
     * 获取当前登录用户实体，未登录返回 null（供游客可访问的接口使用）
     */
    public static User getCurrentUserOrNull() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof User user) {
            return user;
        }
        return null;
    }

    /**
     * 获取当前登录用户ID
     */
    public static Long getUserId() {
        return getCurrentUser().getId();
    }

    /**
     * 判断当前用户是否为管理员
     */
    public static boolean isAdmin() {
        return "ADMIN".equals(getCurrentUser().getRole());
    }
}
