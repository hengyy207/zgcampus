package com.zgcampus.controller;

import com.zgcampus.annotation.OperationLog;
import com.zgcampus.annotation.RateLimit;
import com.zgcampus.annotation.RateLimitType;
import com.zgcampus.common.PageResult;
import com.zgcampus.common.Result;
import com.zgcampus.dto.PostCreateDTO;
import com.zgcampus.dto.PostQueryDTO;
import com.zgcampus.dto.PostUpdateDTO;
import com.zgcampus.service.PostService;
import com.zgcampus.vo.PostDetailVO;
import com.zgcampus.vo.PostVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 帖子接口
 */
@Tag(name = "帖子模块", description = "发布、列表、详情、删除")
@RestController
@RequestMapping("/post")
@RequiredArgsConstructor
public class PostController {

    private final PostService postService;

    @Operation(summary = "发布帖子")
    @PostMapping
    // 发帖按用户限流：1 分钟最多 10 篇（防刷屏）；按用户而不是 IP，避免同一校园网出口互相误伤
    @RateLimit(type = RateLimitType.USER, limit = 10, window = 60,
            prefix = "post:create", message = "发帖太频繁，请稍后再试")
    public Result<Void> createPost(@Valid @RequestBody PostCreateDTO dto) {
        postService.createPost(dto);
        return Result.success();
    }

    @Operation(summary = "分页查询帖子列表（支持分类过滤、关键字搜索）")
    @GetMapping("/page")
    public Result<PageResult<PostVO>> pagePosts(PostQueryDTO dto) {
        return Result.success(postService.pagePosts(dto));
    }

    @Operation(summary = "查看帖子详情（含评论，自动统计浏览量）")
    @GetMapping("/{id}")
    public Result<PostDetailVO> getPostDetail(@PathVariable Long id) {
        return Result.success(postService.getDetail(id));
    }

    @Operation(summary = "删除帖子（本人或管理员）")
    @DeleteMapping("/{id}")
    // 删除属于敏感操作，留审计记录
    @OperationLog("删除帖子")
    public Result<Void> deletePost(@PathVariable Long id) {
        postService.deletePost(id);
        return Result.success();
    }

    @Operation(summary = "编辑帖子（本人或管理员）")
    @PutMapping("/{id}")
    public Result<Void> updatePost(@PathVariable Long id, @Valid @RequestBody PostUpdateDTO dto) {
        postService.updatePost(id, dto);
        return Result.success();
    }

    @Operation(summary = "我的帖子（分页）")
    @GetMapping("/my")
    public Result<PageResult<PostVO>> myPosts(PostQueryDTO dto) {
        return Result.success(postService.pageMyPosts(dto));
    }

    @Operation(summary = "热榜（按点赞数×3 + 浏览数×1 排序）")
    @GetMapping("/hot")
    public Result<List<PostVO>> hotPosts(@RequestParam(defaultValue = "10") int limit) {
        return Result.success(postService.listHotPosts(limit));
    }
}
