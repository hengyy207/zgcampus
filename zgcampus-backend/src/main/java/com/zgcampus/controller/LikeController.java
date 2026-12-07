package com.zgcampus.controller;

import com.zgcampus.common.Result;
import com.zgcampus.service.LikeService;
import com.zgcampus.vo.LikeStatusVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 点赞接口
 */
@Tag(name = "点赞模块", description = "点赞/取消点赞、查询点赞状态")
@RestController
@RequestMapping("/like")
@RequiredArgsConstructor
public class LikeController {

    private final LikeService likeService;

    @Operation(summary = "点赞 / 取消点赞（再次点击取消）")
    @PostMapping("/{postId}")
    public Result<LikeStatusVO> toggleLike(@PathVariable Long postId) {
        return Result.success(likeService.toggleLike(postId));
    }

    @Operation(summary = "查询帖子点赞状态和数量")
    @GetMapping("/post/{postId}")
    public Result<LikeStatusVO> getStatus(@PathVariable Long postId) {
        return Result.success(likeService.getStatus(postId));
    }
}
