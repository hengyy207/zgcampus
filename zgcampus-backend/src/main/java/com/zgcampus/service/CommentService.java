package com.zgcampus.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.zgcampus.common.PageResult;
import com.zgcampus.dto.CommentCreateDTO;
import com.zgcampus.dto.CommentQueryDTO;
import com.zgcampus.dto.PageQueryDTO;
import com.zgcampus.entity.Comment;
import com.zgcampus.vo.CommentVO;

/**
 * 评论服务接口
 */
public interface CommentService extends IService<Comment> {

    /**
     * 发表评论
     */
    void addComment(CommentCreateDTO dto);

    /**
     * 分页查询某帖子的评论（按时间倒序，最新评论在最前）
     */
    PageResult<CommentVO> pageCommentsByPostId(CommentQueryDTO dto);

    /**
     * 删除评论：本人或管理员
     */
    void deleteComment(Long id);

    /**
     * 我的评论（分页）
     */
    PageResult<CommentVO> pageMyComments(PageQueryDTO dto);
}