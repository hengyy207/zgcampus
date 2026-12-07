package com.zgcampus.common;

/**
 * Redis 缓存 key 常量
 * 统一管理，避免各处硬编码字符串
 */
public interface RedisConstants {

    /** 帖子详情缓存：post:detail:{postId} */
    String POST_DETAIL_KEY = "post:detail:";

    /** 帖子详情缓存重建锁：post:detail:lock:{postId}，防止缓存击穿时大量请求同时回源 */
    String POST_DETAIL_LOCK_KEY = "post:detail:lock:";

    /** 点赞用户集合：like:users:{postId}，value 为点赞过的用户ID集合 */
    String LIKE_USERS_KEY = "like:users:";

    /** 帖子热榜：ZSet，member 为帖子ID，score 为热度分 */
    String POST_HOT_KEY = "post:hot";

    /**
     * 待回写的浏览量：Hash，field 为帖子ID，value 为"还没写进数据库的浏览数"
     * 每次浏览只 HINCRBY 这个 Hash，由定时任务攒一批后一条 SQL 批量累加进 MySQL
     */
    String VIEW_DELTA_KEY = "post:view:delta";

    /**
     * 接口限流：rate:limit:{前缀}:{维度}，ZSet 存窗口内的请求时间戳
     * 例如 rate:limit:UserController.login:ip:127.0.0.1
     */
    String RATE_LIMIT_KEY = "rate:limit:";

    /**
     * 登录白名单：login:user:{userId}，Set 存该用户所有有效 Token 的 jti
     * 登录时加入、登出时移除、踢人时整个删除；
     * 每个请求都会校验"这个 jti 还在不在里面"，不在就当作未登录
     */
    String LOGIN_USER_TOKENS_KEY = "login:user:";
}
