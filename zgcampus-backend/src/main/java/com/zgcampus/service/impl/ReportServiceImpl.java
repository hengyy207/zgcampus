package com.zgcampus.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.zgcampus.common.AuditConstants;
import com.zgcampus.common.BusinessException;
import com.zgcampus.common.PageResult;
import com.zgcampus.common.ReportReason;
import com.zgcampus.common.ResultCode;
import com.zgcampus.dto.ReportCreateDTO;
import com.zgcampus.dto.ReportHandleDTO;
import com.zgcampus.dto.ReportQueryDTO;
import com.zgcampus.entity.Post;
import com.zgcampus.entity.Report;
import com.zgcampus.entity.User;
import com.zgcampus.mapper.PostMapper;
import com.zgcampus.mapper.ReportMapper;
import com.zgcampus.mapper.UserMapper;
import com.zgcampus.security.SecurityUtils;
import com.zgcampus.service.PostService;
import com.zgcampus.service.ReportService;
import com.zgcampus.vo.ReportVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 内容治理服务实现
 *
 * 设计上的三个取舍，写在这里免得以后自己都忘了：
 *
 * 1. 采用"先发布、后审核"（post-moderation），而不是"先审后发"
 *    论坛的核心体验是发完立刻能看到自己的帖子。先审后发要么让用户干等，
 *    要么得接一套 AI 自动审核，投入产出比不适合这个阶段。
 *    所以默认策略是：正常发布 → 被举报累积到阈值 → 自动下架待审 → 人工判定。
 *
 * 2. 阈值触发的是"隐藏"而不是"删除"
 *    审核动作必须可逆。误判、恶意举报都是真实存在的，
 *    如果一达阈值就删，误伤的帖子再也回不来了。
 *
 * 3. 判定成立时，同帖的待处理举报一次性全部结案
 *    否则一篇帖子被 8 个人举报，管理员得点 8 次"成立"，
 *    点完之后列表里还剩 7 条，看起来像没处理干净。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReportServiceImpl extends ServiceImpl<ReportMapper, Report> implements ReportService {

    private final PostMapper postMapper;
    private final UserMapper userMapper;
    /** 审核状态迁移、违规删除都交给 PostService，保证缓存/热榜/浏览量的清理逻辑只有一份 */
    private final PostService postService;

    /**
     * 举报数阈值：待处理举报达到该值即自动转入待审核
     * 默认 5，可通过配置或环境变量调整（演示时可以改成 1，方便验证）
     */
    @Value("${zgcampus.moderation.report-threshold:5}")
    private int reportThreshold;

    /** 补充说明的入库长度，与 DTO 上的 @Size、建表语句的 VARCHAR(200) 保持一致 */
    private static final int MAX_DETAIL_LENGTH = 200;

    // ---------------------------------------------------------------- 用户侧：举报

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createReport(ReportCreateDTO dto) {
        Long userId = SecurityUtils.getUserId();

        // 1. 校验举报理由：收的是字符串，这里翻译成枚举，非法值直接拒
        if (ReportReason.of(dto.getReason()) == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "举报理由不合法");
        }

        // 2. 帖子必须存在（已被作者删除的帖子查不到，@TableLogic 自动过滤）
        Post post = postMapper.selectById(dto.getPostId());
        if (post == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "帖子不存在或已被删除");
        }
        // 3. 不能举报自己的帖子：这条规则拦掉的是"发帖后自己举报自己"这种刷数据的测试行为，
        //    顺带也让审核队列干净一些
        if (Objects.equals(post.getUserId(), userId)) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "不能举报自己的帖子");
        }

        // 4. 重复举报校验
        //    先查一次是为了给出友好提示（数据库唯一索引报出来的是 SQL 异常）；
        //    但真正保证唯一性的是 uk_reporter_post 索引 —— 两个请求同时查都是 0 条时，
        //    第二个 insert 会被索引挡下，所以下面还要 catch DuplicateKeyException
        Long exists = baseMapper.selectCount(new LambdaQueryWrapper<Report>()
                .eq(Report::getReporterId, userId)
                .eq(Report::getPostId, dto.getPostId()));
        if (exists != null && exists > 0) {
            throw new BusinessException("你已经举报过该内容，请等待管理员处理");
        }

        Report report = new Report();
        report.setPostId(dto.getPostId());
        report.setReporterId(userId);
        report.setReason(dto.getReason().trim().toUpperCase());
        report.setDetail(truncate(dto.getDetail()));
        report.setStatus(AuditConstants.REPORT_STATUS_PENDING);
        report.setCreateTime(LocalDateTime.now());
        try {
            baseMapper.insert(report);
        } catch (DuplicateKeyException e) {
            // 并发下两个相同举报同时进来，唯一索引把后到的那个挡住了
            throw new BusinessException("你已经举报过该内容，请等待管理员处理");
        }

        // 5. 阈值判断：该帖子的"待处理"举报数达到阈值就转入待审核
        long pending = countPendingReports(dto.getPostId());
        log.info("新增举报：postId={}，reporterId={}，该帖待处理举报数={}", dto.getPostId(), userId, pending);
        if (pending >= reportThreshold) {
            postService.markPending(dto.getPostId());
        }
    }

    // ---------------------------------------------------------------- 管理侧：审核

    @Override
    public PageResult<ReportVO> pageReports(ReportQueryDTO dto) {
        // 排序：待处理（status=0）永远排在最前，同组内按时间倒序（最新的举报优先看），
        // 最后用 id 兜底 —— 和评论分页踩过的坑一样，只按时间排序在同毫秒数据上不稳定
        Page<Report> page = baseMapper.selectPage(new Page<>(dto.getPage(), dto.getSize()),
                new LambdaQueryWrapper<Report>()
                        .eq(dto.getStatus() != null, Report::getStatus, dto.getStatus())
                        .orderByAsc(Report::getStatus)
                        .orderByDesc(Report::getCreateTime)
                        .orderByDesc(Report::getId));
        return PageResult.of(convertToVOList(page.getRecords()), page.getTotal(),
                dto.getPage(), dto.getSize());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void handleReport(Long reportId, ReportHandleDTO dto) {
        Report report = baseMapper.selectById(reportId);
        if (report == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "举报记录不存在");
        }
        // 已处理的举报不能再处理一次：否则同一篇帖子会被反复"删一次""恢复一次"，
        // 状态机也会被写成 2 → 1 这种不该存在的迁移
        if (!Objects.equals(report.getStatus(), AuditConstants.REPORT_STATUS_PENDING)) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "该举报已处理，请勿重复操作");
        }

        String result = dto.getResult() == null ? "" : dto.getResult().trim().toUpperCase();
        Long handlerId = SecurityUtils.getUserId();
        LocalDateTime now = LocalDateTime.now();
        String remark = truncate(dto.getRemark());
        String postId = String.valueOf(report.getPostId());

        if (AuditConstants.HANDLE_CONFIRM.equals(result)) {
            // ---- 判定：举报成立 ----
            // 一次性结案该帖所有待处理举报（含当前这条），避免管理员重复点击
            baseMapper.update(null, new LambdaUpdateWrapper<Report>()
                    .eq(Report::getPostId, report.getPostId())
                    .eq(Report::getStatus, AuditConstants.REPORT_STATUS_PENDING)
                    .set(Report::getStatus, AuditConstants.REPORT_STATUS_CONFIRMED)
                    .set(Report::getHandlerId, handlerId)
                    .set(Report::getHandleRemark, remark)
                    .set(Report::getHandleTime, now));
            // 帖子按违规逻辑删除（同时清缓存、移出热榜、清待回写浏览量）
            postService.removeByModeration(report.getPostId());
            log.info("举报成立，帖子已下架：reportId={}，postId={}", reportId, postId);

        } else if (AuditConstants.HANDLE_REJECT.equals(result)) {
            // ---- 判定：举报不成立 ----
            baseMapper.update(null, new LambdaUpdateWrapper<Report>()
                    .eq(Report::getId, reportId)
                    .eq(Report::getStatus, AuditConstants.REPORT_STATUS_PENDING)
                    .set(Report::getStatus, AuditConstants.REPORT_STATUS_REJECTED)
                    .set(Report::getHandlerId, handlerId)
                    .set(Report::getHandleRemark, remark)
                    .set(Report::getHandleTime, now));

            // 只有"这篇帖子已经没有待处理举报"时才恢复上架：
            // 被 5 个人举报的帖子，管理员驳回了其中 1 条，剩下 4 条还在队列里，
            // 这时候把帖子放回广场显然不合适
            if (countPendingReports(report.getPostId()) == 0) {
                postService.restoreFromPending(report.getPostId());
            }
            log.info("举报被驳回：reportId={}，postId={}", reportId, postId);

        } else {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(),
                    "处理结果不合法，只支持 CONFIRM / REJECT");
        }
    }

    // ---------------------------------------------------------------- 私有方法

    /** 统计某篇帖子的待处理举报数（阈值判断和恢复判断都用它） */
    private long countPendingReports(Long postId) {
        Long count = baseMapper.selectCount(new LambdaQueryWrapper<Report>()
                .eq(Report::getPostId, postId)
                .eq(Report::getStatus, AuditConstants.REPORT_STATUS_PENDING));
        return count == null ? 0L : count;
    }

    /** 截断超长文本，防止绕过前端校验直接调接口塞超长内容 */
    private String truncate(String text) {
        if (!StringUtils.hasText(text)) {
            return "";
        }
        String trimmed = text.trim();
        return trimmed.length() > MAX_DETAIL_LENGTH
                ? trimmed.substring(0, MAX_DETAIL_LENGTH)
                : trimmed;
    }

    /**
     * 批量转 VO
     *
     * 三条批量查询解决所有关联信息：帖子、举报人、处理人。
     * 不要写成 for 循环里逐条 selectById —— 一页 10 条就是 30 次查询（典型 N+1）。
     */
    private List<ReportVO> convertToVOList(List<Report> reports) {
        if (reports == null || reports.isEmpty()) {
            return Collections.emptyList();
        }
        // 帖子可能已被删除：selectBatchIds 走的是逻辑删除过滤，查不到就是查不到，
        // 所以下面要做 null 判断，给"帖子已删除"占位文案
        List<Long> postIds = reports.stream().map(Report::getPostId).distinct().toList();
        Map<Long, Post> postMap = postMapper.selectBatchIds(postIds).stream()
                .collect(Collectors.toMap(Post::getId, Function.identity()));

        // 举报人 + 处理人 + **帖子作者** 一起批量查
        // 帖子作者这一项很容易漏：他既不是举报人也不是处理人，
        // 但列表要显示"谁的帖子被举报了"，不一起查出来就会显示"未知用户"
        List<Long> userIds = new ArrayList<>();
        reports.forEach(r -> {
            userIds.add(r.getReporterId());
            userIds.add(r.getHandlerId());
        });
        postMap.values().forEach(p -> userIds.add(p.getUserId()));
        List<Long> distinctUserIds = userIds.stream().filter(Objects::nonNull).distinct().toList();
        Map<Long, User> userMap = distinctUserIds.isEmpty()
                ? Collections.emptyMap()
                : userMapper.selectBatchIds(distinctUserIds).stream()
                        .collect(Collectors.toMap(User::getId, Function.identity()));

        return reports.stream().map(report -> {
            ReportVO vo = new ReportVO();
            vo.setId(report.getId());
            vo.setPostId(report.getPostId());
            vo.setReporterId(report.getReporterId());
            vo.setReason(report.getReason());
            vo.setDetail(report.getDetail());
            vo.setStatus(report.getStatus());
            vo.setHandleRemark(report.getHandleRemark());
            vo.setHandleTime(report.getHandleTime());
            vo.setCreateTime(report.getCreateTime());

            Post post = postMap.get(report.getPostId());
            if (post != null) {
                vo.setPostTitle(post.getTitle());
                vo.setPostStatus(post.getStatus());
                User author = userMap.get(post.getUserId());
                vo.setPostAuthor(author != null ? author.getUsername() : "未知用户");
            } else {
                vo.setPostTitle("帖子已删除");
                vo.setPostAuthor("-");
            }

            User reporter = userMap.get(report.getReporterId());
            vo.setReporterName(reporter != null ? reporter.getUsername() : "未知用户");

            if (report.getHandlerId() != null) {
                User handler = userMap.get(report.getHandlerId());
                vo.setHandlerName(handler != null ? handler.getUsername() : "未知管理员");
            }
            return vo;
        }).collect(Collectors.toList());
    }
}
