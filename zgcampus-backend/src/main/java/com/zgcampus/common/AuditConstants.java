package com.zgcampus.common;

/**
 * 内容治理相关状态常量
 *
 * 为什么不用魔法数字 0/1/2：
 * 一旦状态多了，代码里到处出现 `if (status == 1)`，过两周自己都说不清 1 是"待审"还是"通过"。
 * 统一在这里定义，配合下面的注释，读代码时不用再回头翻建表语句。
 *
 * 两条状态机是独立的，不要混用：
 * - 帖子状态：作者/内容维度的可见性
 * - 举报状态：一次举报的处理结论
 */
public interface AuditConstants {

    // ---------------- 帖子审核状态（post.status） ----------------

    /** 正常：对外可见 */
    int POST_STATUS_NORMAL = 0;

    /** 待审核：被举报数达到阈值，前台隐藏，等管理员判定 */
    int POST_STATUS_PENDING = 1;

    /** 已驳回：管理员判定违规（帖子同时被逻辑删除，此状态仅用于留痕） */
    int POST_STATUS_REJECTED = 2;

    // ---------------- 举报处理状态（report.status） ----------------

    /** 待处理：已进入审核队列 */
    int REPORT_STATUS_PENDING = 0;

    /** 举报成立：内容违规，帖子已被删除 */
    int REPORT_STATUS_CONFIRMED = 1;

    /** 举报不成立：驳回举报，帖子维持原状 */
    int REPORT_STATUS_REJECTED = 2;

    // ---------------- 管理员处理结论（ReportHandleDTO.result） ----------------

    /** 举报成立：内容违规，帖子按违规删除 */
    String HANDLE_CONFIRM = "CONFIRM";

    /** 举报不成立：驳回举报 */
    String HANDLE_REJECT = "REJECT";
}
