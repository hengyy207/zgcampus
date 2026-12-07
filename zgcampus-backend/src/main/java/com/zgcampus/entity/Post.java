package com.zgcampus.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 帖子实体，对应数据库 post 表
 */
@Data
@TableName("post")
public class Post {

    /** 帖子ID */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 作者ID */
    private Long userId;

    /** 分类ID */
    private Long categoryId;

    /** 标题 */
    private String title;

    /** 内容 */
    private String content;

    /**
     * 配图URL，多张用英文逗号分隔（如 /uploads/2026/10/20/a.jpg,/uploads/2026/10/20/b.jpg）
     * URL 由后端上传接口生成，本身不含逗号，所以用逗号分隔是安全的
     */
    private String images;

    /** 浏览数量 */
    private Integer viewCount;

    /** 点赞数量 */
    private Integer likeCount;

    /**
     * 审核状态：0 正常 / 1 待审核 / 2 已驳回
     *
     * 和 deleted 的区别：
     * - deleted 是"作者或管理员主动删除"，逻辑删除后任何查询都查不到
     * - status 是"内容治理"维度：被举报数达阈值时置为 1，帖子并未删除，
     *   只是对普通用户隐藏，管理员判定后要么恢复 0、要么置 2 并逻辑删除
     * 两者分开的好处是：审核动作可逆（误判可以放回来），删除动作不可逆
     */
    private Integer status;

    /** 发布时间 */
    private LocalDateTime createTime;

    /** 更新时间 */
    private LocalDateTime updateTime;

    /**
     * 逻辑删除标记：0 未删除 / 1 已删除
     * 加了 @TableLogic 之后，deleteById 会变成 UPDATE ... SET deleted = 1，
     * 所有查询会自动追加 WHERE deleted = 0，数据不会真的从库里消失
     */
    @TableLogic
    private Integer deleted;
}
