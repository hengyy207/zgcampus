package com.zgcampus.controller;

import com.zgcampus.annotation.RateLimit;
import com.zgcampus.annotation.RateLimitType;
import com.zgcampus.common.Result;
import com.zgcampus.dto.ReportCreateDTO;
import com.zgcampus.service.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 举报接口（登录用户）
 */
@Tag(name = "举报模块", description = "用户举报违规内容")
@RestController
@RequestMapping("/report")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    @Operation(summary = "举报帖子")
    @PostMapping
    // 限流维度选 USER 而不是 IP：举报是"人对内容"的行为，
    // 同一校园网出口下（NAT）很多用户共用 IP，按 IP 限流会互相误伤
    @RateLimit(type = RateLimitType.USER, limit = 5, window = 60,
            prefix = "report:create", message = "举报过于频繁，请稍后再试")
    public Result<Void> createReport(@Valid @RequestBody ReportCreateDTO dto) {
        reportService.createReport(dto);
        return Result.success();
    }
}
