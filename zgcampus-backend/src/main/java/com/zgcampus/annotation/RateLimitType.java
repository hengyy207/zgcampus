package com.zgcampus.annotation;

/**
 * 限流维度：按什么来区分「谁」在被限流
 */
public enum RateLimitType {

    /**
     * 按客户端 IP：适合**未登录**也能调的接口（登录、注册）
     * 因为这些接口执行时还不知道用户是谁
     */
    IP,

    /**
     * 按登录用户ID：适合需要登录的接口（发帖、评论）
     * 比 IP 更准 —— 同一个校园网出口下几百个学生共用一个 IP，
     * 按 IP 限流会互相误伤
     */
    USER
}