package com.zgcampus.vo;

import com.zgcampus.common.AuditConstants;
import com.zgcampus.common.ReportReason;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 举报记录返回数据（后台审核列表用）
 *
 * 除了 id，前端展示的全是"名字"而不是"ID"：
 * 举报人、帖子作者、举报理由中文、状态中文。这些都在 Service 里批量查出来，
 * 避免前端拿着 ID 再挨个请求（那才是真正的 N+1，只是从后端挪到了前端）。
 */
@Data
public class ReportVO {

    /** 举报ID */
    private Long id;

    /** 被举报帖子ID */
    private Long postId;

    /** 帖子标题（帖子已删除时给占位文案，否则审核列表会显示空白） */
    private String postTitle;

    /** 帖子作者名 */
    private String postAuthor;

    /** 帖子当前审核状态：0正常 1待审核 2已驳回 */
    private Integer postStatus;

    /** 举报人ID */
    private Long reporterId;

    /** 举报人用户名 */
    private String reporterName;

    /** 举报理由（枚举名，前端做逻辑判断用） */
    private String reason;

    /** 补充说明 */
    private String detail;

    /** 处理状态：0待处理 1举报成立 2举报不成立 */
    private Integer status;

    /** 处理人用户名 */
    private String handlerName;

    /** 处理备注 */
    private String handleRemark;

    /** 处理时间 */
    private LocalDateTime handleTime;

    /** 举报时间 */
    private LocalDateTime createTime;

    /**
     * 举报理由中文（由枚举翻译而来，不落库）
     * 写成 getter 而不是字段：JSON 序列化时 Jackson 会把它当成一个普通属性输出，
     * 前端可以直接绑定，后端也不用在 Service 里逐条 set。
     */
    public String getReasonLabel() {
        return ReportReason.labelOf(reason);
    }

    /** 处理状态中文 */
    public String getStatusLabel() {
        if (status == null) {
            return "未知";
        }
        return switch (status) {
            case AuditConstants.REPORT_STATUS_PENDING -> "待处理";
            case AuditConstants.REPORT_STATUS_CONFIRMED -> "举报成立";
            case AuditConstants.REPORT_STATUS_REJECTED -> "举报不成立";
            default -> "未知";
        };
    }
}
