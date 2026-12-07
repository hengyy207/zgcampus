package com.zgcampus.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 操作日志（对应表 operation_log）
 *
 * 类名之所以带 Record 后缀：切面注解叫 OperationLog，
 * 如果实体也叫 OperationLog，两个同名的类在切面里要同时 import 会打架。
 * 类名和表名不同没关系，@TableName 已经指定了映射关系。
 */
@Data
@TableName("operation_log")
public class OperationLogRecord {

    /** 日志ID */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 操作人ID（未登录为空） */
    private Long userId;

    /** 操作人用户名：冗余存一份，用户改名或注销后日志仍然可读 */
    private String username;

    /** 操作描述，如"删除帖子" */
    private String operation;

    /** 目标方法：类名.方法名 */
    private String method;

    /** 请求参数（JSON，已脱敏、已截断） */
    private String params;

    /** 客户端IP */
    private String ip;

    /** 耗时（毫秒） */
    private Long costTime;

    /** 是否成功：true 成功 / false 失败 */
    private Boolean success;

    /** 失败原因（成功时为空） */
    private String errorMsg;

    /** 操作时间 */
    private LocalDateTime createTime;
}