package com.zgcampus.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

/**
 * JWT 工具类
 * 负责生成 Token、解析 Token
 *
 * 一个关键设计：每个 Token 都带一个 jti（JWT ID，唯一编号）。
 * 为什么要它：JWT 本身是无状态的，签名正确就永远认——
 * 想让某个 Token "立即失效"（登出、踢人），必须能**指名道姓**地标记它。
 * 有了 jti，登出时把这个编号从 Redis 白名单里删掉即可，其他设备不受影响。
 */
@Component
public class JwtUtils {

    /** 签名密钥 */
    @Value("${jwt.secret}")
    private String secret;

    /** Token 有效期（毫秒） */
    @Value("${jwt.expiration}")
    private long expiration;

    /**
     * 签发结果：Token 字符串 + 它的唯一编号
     * 调用方需要 jti 去写/删白名单，所以一起返回，省得再解析一次
     */
    public record IssuedToken(String token, String jti) {
    }

    /**
     * 获取签名密钥
     */
    private SecretKey getSigningKey() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 签发一个新 Token
     *
     * @param userId 用户ID
     */
    public IssuedToken issue(Long userId) {
        String jti = UUID.randomUUID().toString();
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + expiration);
        String token = Jwts.builder()
                .setSubject(String.valueOf(userId)) // 用户ID放进主题
                .setId(jti)                          // Token 唯一编号，用于白名单
                .setIssuedAt(now)
                .setExpiration(expiryDate)
                .signWith(getSigningKey(), SignatureAlgorithm.HS256)
                .compact();
        return new IssuedToken(token, jti);
    }

    /**
     * 解析 Token，拿到载荷
     *
     * @return 解析失败（签名不对、已过期、格式错）返回 null
     */
    public Claims parseClaims(String token) {
        try {
            return Jwts.parserBuilder()
                    .setSigningKey(getSigningKey())
                    .build()
                    .parseClaimsJws(token)
                    .getBody();
        } catch (Exception e) {
            // Token 过期、被篡改等都走这里
            return null;
        }
    }

    /**
     * 从 Token 中解析出用户ID
     *
     * @return 用户ID，解析失败返回 null
     */
    public Long getUserIdFromToken(String token) {
        Claims claims = parseClaims(token);
        if (claims == null) {
            return null;
        }
        try {
            return Long.parseLong(claims.getSubject());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * 校验 Token 是否有效（只看签名和过期时间，不看白名单）
     */
    public boolean validateToken(String token) {
        return parseClaims(token) != null;
    }

    /**
     * Token 的配置有效期（毫秒），续期逻辑要用它算"剩多少算快过期了"
     */
    public long getExpirationMillis() {
        return expiration;
    }
}