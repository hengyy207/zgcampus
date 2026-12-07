package com.zgcampus.controller;

import com.zgcampus.annotation.OperationLog;
import com.zgcampus.annotation.RateLimit;
import com.zgcampus.annotation.RateLimitType;
import com.zgcampus.common.PageResult;
import com.zgcampus.common.Result;
import com.zgcampus.dto.CommentCreateDTO;
import com.zgcampus.dto.CommentQueryDTO;
import com.zgcampus.dto.PageQueryDTO;
import com.zgcampus.service.CommentService;
import com.zgcampus.vo.CommentVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 评论接口
 */
@Tag(name = "评论模块", description = "发表评论、分页查询评论、删除评论")
@RestController
@RequestMapping("/comment")
@RequiredArgsConstructor
public class CommentController {

    private final CommentService commentService;

    @Operation(summary = "发表评论")
    @PostMapping
    // 评论按用户限流：1 分钟最多 20 条（防灌水）
    @RateLimit(type = RateLimitType.USER, limit = 20, window = 60,
            prefix = "comment:create", message = "评论太频繁，请稍后再试")
    public Result<Void> addComment(@Valid @RequestBody CommentCreateDTO dto) {
        commentService.addComment(dto);
        return Result.success();
    }

    @Operation(summary = "分页查询某帖子的评论（最新在前）")
    @GetMapping("/page")
    public Result<PageResult<CommentVO>> pageComments(CommentQueryDTO dto) {
        return Result.success(commentService.pageCommentsByPostId(dto));
    }

    @Operation(summary = "删除评论（本人或管理员）")
    @DeleteMapping("/{id}")
    @OperationLog("删除评论")
    public Result<Void> deleteComment(@PathVariable Long id) {
        commentService.deleteComment(id);
        return Result.success();
    }

    @Operation(summary = "我的评论（分页）")
    @GetMapping("/my")
    public Result<PageResult<CommentVO>> myComments(PageQueryDTO dto) {
        return Result.success(commentService.pageMyComments(dto));
    }
}