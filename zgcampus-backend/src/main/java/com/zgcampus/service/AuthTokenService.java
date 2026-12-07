package com.zgcampus.service;

/**
 * 登录状态（Token 白名单）服务
 *
 * 解决的是 JWT 的天然短板：**Token 一旦签发就无法撤销**。
 * 用户点"退出登录"、管理员要把某人踢下线、或者 Token 被盗需要立即作废，
 * 纯 JWT 都做不到 —— 因为服务端根本没存过它，签名正确就永远认。
 *
 * 白名单思路：登录时把 Token 的唯一编号（jti）记进 Redis，
 * 之后每个请求都问一句"这个编号还在吗"，不在就当作未登录。
 * 代价是每个请求多一次 Redis 查询（微秒级），换来的是"可撤销"的能力。
 *
 * 另一种思路叫黑名单：只在登出时把 jti 记进 Redis，校验时问"这个编号在黑名单里吗"。
 * 对比一下：
 *   白名单：多一次读，但能"踢人"、能"查看在线会话"、能限制单点登录
 *   黑名单：只在登出时写一次，读的压力更小，但没法批量踢人，且黑名单会随登出次数膨胀
 * 论坛这种需要"管理员踢人"的场景，白名单更合适。
 */
public interface AuthTokenService {

    /**
     * 登录成功后登记：把 jti 写进白名单
     */
    void register(Long userId, String jti);

    /**
     * 校验：这个 Token 还在白名单里吗（没登出、没被踢）
     */
    boolean isValid(Long userId, String jti);

    /**
     * 登出：只移除当前这一个 Token，其他设备不受影响
     */
    void remove(Long userId, String jti);

    /**
     * 踢人：移除该用户的全部 Token，所有设备一起下线
     */
    void removeAll(Long userId);

    /**
     * 当前在线会话数（该用户有几个有效 Token）
     */
    long countSessions(Long userId);
}