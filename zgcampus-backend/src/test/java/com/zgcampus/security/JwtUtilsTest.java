package com.zgcampus.security;

import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * JwtUtils 单元测试
 *
 * 特点：不启动 Spring、不连数据库、不连 Redis，毫秒级跑完。
 * 这类"纯逻辑"的类最适合写单元测试——依赖越少，测试越稳、越快。
 */
class JwtUtilsTest {

    /** 被测对象：直接 new，不用 Spring 容器 */
    private JwtUtils jwtUtils;

    @BeforeEach
    void setUp() {
        jwtUtils = new JwtUtils();
        // 这两个值平时由 Spring 从 application.yml 注入（@Value），
        // 单元测试里没有容器，只能用反射手动塞进去
        ReflectionTestUtils.setField(jwtUtils, "secret",
                "zgcampus-jwt-secret-key-2024-must-be-long-enough-for-hs256");
        ReflectionTestUtils.setField(jwtUtils, "expiration", 24 * 60 * 60 * 1000L);
    }

    @Test
    @DisplayName("签发的 Token 能解析出同一个用户ID和 jti")
    void issueAndParse() {
        JwtUtils.IssuedToken issued = jwtUtils.issue(7L);

        Claims claims = jwtUtils.parseClaims(issued.token());

        assertThat(claims).isNotNull();
        assertThat(claims.getSubject()).isEqualTo("7");
        // jti 是白名单的关键：Token 字符串本身太长，用这个短编号做标识
        assertThat(claims.getId()).isEqualTo(issued.jti());
        assertThat(jwtUtils.getUserIdFromToken(issued.token())).isEqualTo(7L);
    }

    @Test
    @DisplayName("被篡改的 Token 解析失败（签名校验生效）")
    void tamperedTokenIsRejected() {
        String token = jwtUtils.issue(7L).token();
        // 改掉签名最后几个字符，模拟有人手动改 Token
        String tampered = token.substring(0, token.length() - 3) + "abc";

        assertThat(jwtUtils.parseClaims(tampered)).isNull();
        assertThat(jwtUtils.getUserIdFromToken(tampered)).isNull();
        assertThat(jwtUtils.validateToken(tampered)).isFalse();
    }

    @Test
    @DisplayName("已过期的 Token 解析失败")
    void expiredTokenIsRejected() {
        // 把有效期改成负数，签出来的 Token 一出生就是过期的
        ReflectionTestUtils.setField(jwtUtils, "expiration", -1000L);
        String token = jwtUtils.issue(7L).token();

        assertThat(jwtUtils.parseClaims(token)).isNull();
    }

    @Test
    @DisplayName("两次签发的 jti 必须不同（否则踢人会误伤别人）")
    void jtiIsUnique() {
        String first = jwtUtils.issue(7L).jti();
        String second = jwtUtils.issue(7L).jti();

        assertThat(first).isNotEqualTo(second);
    }
}