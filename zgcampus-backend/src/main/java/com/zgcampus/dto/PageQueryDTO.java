package com.zgcampus.dto;

import lombok.Data;

/**
 * 分页查询公共参数
 *
 * 【为什么要在这里做上限校验】
 * 如果没有上限，攻击者（或者只是前端写错）传一个 ?size=999999，
 * 后端就会真的去数据库捞 100 万条记录并序列化成 JSON ——
 * 一次 GET 请求就能把内存和带宽打满，这是最廉价的拒绝服务手段。
 * 改在父类里一次，所有分页接口（帖子/评论/用户/操作日志）自动全部生效，
 * 不用去每个 Service 里重复写判断。
 *
 * 采用"静默截断"而不是"抛 400"：列表页因为一个越界的 size 直接报错，
 * 对用户体验的损失比"多给了几页数据"更大；截断后前端翻页逻辑照常工作。
 */
@Data
public class PageQueryDTO {

    /** 每页最大条数：超过一律按此值截断（100 条足以覆盖正常浏览场景） */
    public static final long MAX_SIZE = 100;

    /** 默认每页条数 */
    public static final long DEFAULT_SIZE = 10;

    /** 页码，默认第1页 */
    private long page = 1;

    /** 每页大小，默认10条 */
    private long size = DEFAULT_SIZE;

    /**
     * 页码下限保护：page < 1 时按第 1 页处理
     * （LIMIT 的 offset 为负数会让 MySQL 直接抛 SQL 语法错误）
     */
    public long getPage() {
        return page < 1 ? 1 : page;
    }

    /**
     * 每页条数上下限保护：小于 1 用默认值，大于上限按上限截断
     *
     * 注意这里是"读写分离"的：setter 存客户端传来的原始值，getter 返回安全值。
     * 好处是操作日志/参数调试时仍能看到真实入参，便于定位"谁在刷 size"。
     */
    public long getSize() {
        if (size < 1) {
            return DEFAULT_SIZE;
        }
        return Math.min(size, MAX_SIZE);
    }
}
