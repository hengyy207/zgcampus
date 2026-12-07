package com.zgcampus.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 举报记录实体，对应数据库 report 表
 *
 * 一次举报 = 一行记录，状态机：0 待处理 → 1 举报成立 / 2 举报不成立
 * 唯一索引 uk_reporter_post 保证"一个人对同一篇帖子只能举报一次"，
 * 既防刷举报，也让"待处理举报数"这个阈值判断不会被同一个人重复计数。
 */
@Data
@TableName("report")
public class Report {

    /** 举报ID */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 被举报的帖子ID */
    private Long postId;

    /** 举报人ID */
    private Long reporterId;

    /** 举报理由（ReportReason 的枚举名） */
    private String reason;

    /** 补充说明（可选，前端限制 200 字） */
    private String detail;

    /** 处理状态：0待处理 1举报成立 2举报不成立 */
    private Integer status;

    /** 处理人ID（管理员），待处理时为空 */
    private Long handlerId;

    /** 处理备注 */
    private String handleRemark;

    /** 处理时间 */
    private LocalDateTime handleTime;

    /** 举报时间 */
    private LocalDateTime createTime;
}
