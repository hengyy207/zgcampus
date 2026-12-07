package com.zgcampus.controller;

import com.zgcampus.annotation.OperationLog;
import com.zgcampus.common.PageResult;
import com.zgcampus.common.Result;
import com.zgcampus.dto.AdminUserQueryDTO;
import com.zgcampus.dto.PageQueryDTO;
import com.zgcampus.dto.PostQueryDTO;
import com.zgcampus.entity.OperationLogRecord;
import com.zgcampus.service.AuthTokenService;
import com.zgcampus.service.OperationLogService;
import com.zgcampus.service.PostService;
import com.zgcampus.service.UserService;
import com.zgcampus.service.ViewCountService;
import com.zgcampus.vo.PostVO;
import com.zgcampus.vo.UserVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 后台管理接口（需要 ADMIN 角色，SecurityConfig 中已限制 /admin/**）
 */
@Tag(name = "后台管理", description = "用户管理、帖子管理（仅管理员）")
@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminController {

    private final UserService userService;
    private final PostService postService;
    private final ViewCountService viewCountService;
    private final OperationLogService operationLogService;
    private final AuthTokenService authTokenService;

    @Operation(summary = "[管理员] 分页查询用户列表")
    @GetMapping("/user/page")
    public Result<PageResult<UserVO>> pageUsers(AdminUserQueryDTO dto) {
        return Result.success(userService.pageUsers(dto));
    }

    @Operation(summary = "[管理员] 删除用户（连带删除其帖子、评论、点赞）")
    @DeleteMapping("/user/{id}")
    // 最高危的操作，必须留底
    @OperationLog("管理员删除用户")
    public Result<Void> deleteUser(@PathVariable Long id) {
        userService.deleteUser(id);
        return Result.success();
    }

    @Operation(summary = "[管理员] 分页查询所有帖子")
    @GetMapping("/post/page")
    public Result<PageResult<PostVO>> pagePosts(PostQueryDTO dto) {
        // 注意用 pagePostsForAdmin：前台用的 pagePosts 会强制过滤 status = 0，
        // 后台如果沿用，被举报下架的帖子在管理列表里就"消失"了，管理员根本看不到
        return Result.success(postService.pagePostsForAdmin(dto));
    }

    @Operation(summary = "[管理员] 删除违规帖子")
    @DeleteMapping("/post/{id}")
    @OperationLog("管理员删除帖子")
    public Result<Void> deletePost(@PathVariable Long id) {
        postService.deletePost(id);
        return Result.success();
    }

    @Operation(summary = "[管理员] 分页查询操作日志（审计）")
    @GetMapping("/log/page")
    public Result<PageResult<OperationLogRecord>> pageLogs(PageQueryDTO dto) {
        return Result.success(operationLogService.pageLogs(dto));
    }

    @Operation(summary = "[管理员] 手动触发一次浏览量回写（把 Redis 缓冲批量写进数据库）")
    @PostMapping("/view-count/flush")
    public Result<Integer> flushViewCount() {
        return Result.success(viewCountService.flushToDatabase());
    }

    @Operation(summary = "[管理员] 强制某用户下线（踢人，所有设备一起失效）")
    @PostMapping("/user/{id}/kick")
    @OperationLog("管理员踢用户下线")
    public Result<Long> kickUser(@PathVariable Long id) {
        // 先数一下有几个会话（方便前端提示"已踢下 N 个设备"），再全部作废
        long sessions = authTokenService.countSessions(id);
        authTokenService.removeAll(id);
        return Result.success(sessions);
    }
}
