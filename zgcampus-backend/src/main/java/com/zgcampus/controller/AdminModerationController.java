package com.zgcampus.controller;

import com.zgcampus.annotation.OperationLog;
import com.zgcampus.common.PageResult;
import com.zgcampus.common.Result;
import com.zgcampus.dto.ReportHandleDTO;
import com.zgcampus.dto.ReportQueryDTO;
import com.zgcampus.service.ReportService;
import com.zgcampus.vo.ReportVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 后台内容治理接口（需要 ADMIN 角色，SecurityConfig 中已限制 /admin/**）
 *
 * 单独建一个 Controller 而不是塞进 AdminController：
 * 用户管理、帖子管理是"平台运营"，举报审核是"内容治理"，
 * 两者的生命周期和权限粒度都可能不同（比如以后可以设"审核员"角色，只管举报不管用户）。
 * 按职责拆开，以后加角色时不用改已有代码。
 */
@Tag(name = "后台-内容治理", description = "举报队列与审核判定（仅管理员）")
@RestController
@RequestMapping("/admin/report")
@RequiredArgsConstructor
public class AdminModerationController {

    private final ReportService reportService;

    @Operation(summary = "[管理员] 分页查询举报（可按处理状态过滤：0待处理/1成立/2不成立）")
    @GetMapping("/page")
    public Result<PageResult<ReportVO>> pageReports(ReportQueryDTO dto) {
        return Result.success(reportService.pageReports(dto));
    }

    @Operation(summary = "[管理员] 处理举报（CONFIRM=违规删除 / REJECT=驳回举报）")
    @PostMapping("/{id}/handle")
    // 判定会直接导致帖子下架，属于不可逆的治理动作，必须留审计记录
    // （谁判的、什么时候判的、判之前看的是什么参数，全部进 operation_log）
    @OperationLog("处理举报")
    public Result<Void> handleReport(@PathVariable Long id, @Valid @RequestBody ReportHandleDTO dto) {
        reportService.handleReport(id, dto);
        return Result.success();
    }
}
