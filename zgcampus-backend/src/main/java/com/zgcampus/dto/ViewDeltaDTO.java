package com.zgcampus.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 浏览量增量（定时回写批量更新用）
 * 定时任务把 Redis 里攒的一批增量打包成 List&lt;ViewDeltaDTO&gt;，
 * 交给 Mapper 用一条 SQL 全部累加进数据库
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ViewDeltaDTO {

    /** 帖子ID */
    private Long id;

    /** 本次要累加到 view_count 上的浏览量 */
    private Long delta;
}