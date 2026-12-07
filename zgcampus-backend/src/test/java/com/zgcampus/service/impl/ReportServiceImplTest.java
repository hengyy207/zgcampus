package com.zgcampus.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.zgcampus.common.AuditConstants;
import com.zgcampus.common.BusinessException;
import com.zgcampus.dto.ReportCreateDTO;
import com.zgcampus.dto.ReportHandleDTO;
import com.zgcampus.entity.Post;
import com.zgcampus.entity.Report;
import com.zgcampus.mapper.PostMapper;
import com.zgcampus.mapper.ReportMapper;
import com.zgcampus.mapper.UserMapper;
import com.zgcampus.security.SecurityUtils;
import com.zgcampus.service.PostService;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 内容治理（举报 + 审核状态机）单元测试
 *
 * 这里盯的是四个"写错了不报错、但线上一定出事"的分支：
 * 1. 阈值判断 —— 差一条就上架/下架，边界必须卡死
 * 2. 状态机迁移 —— 已驳回的帖子不能被"驳回举报"顺手复活
 * 3. 结案逻辑 —— 一篇帖子 8 个人举报，判定成立后不能剩 7 条待处理
 * 4. 越权与重复 —— 自己举报自己、重复举报都要在入口拦住
 *
 * 和项目里其他测试一样：不启动 Spring 容器，全靠 Mockito，跑完不到 1 秒。
 */
@ExtendWith(MockitoExtension.class)
class ReportServiceImplTest {

    /** 被举报的帖子ID */
    private static final long POST_ID = 10L;
    /** 帖子作者 */
    private static final long AUTHOR_ID = 1L;
    /** 举报人 */
    private static final long REPORTER_ID = 2L;
    /** 管理员 */
    private static final long ADMIN_ID = 9L;
    /** 阈值：和生产默认值保持一致 */
    private static final int THRESHOLD = 5;

    @Mock
    private PostMapper postMapper;
    @Mock
    private UserMapper userMapper;
    @Mock
    private ReportMapper reportMapper;
    @Mock
    private PostService postService;

    private ReportServiceImpl reportService;
    private MockedStatic<SecurityUtils> securityUtils;

    /**
     * LambdaUpdateWrapper / LambdaQueryWrapper 里用的是 `Report::getStatus` 这种方法引用，
     * MyBatis-Plus 需要靠"实体的字段缓存"把它翻译成列名 status。
     * 正常启动时这份缓存由 Mapper 扫描自动建立，单元测试没有容器，必须手动初始化一次，
     * 否则会报 "can not find lambda cache for this entity"。
     */
    @BeforeAll
    static void initTableInfoCache() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), Report.class);
    }

    @BeforeEach
    void setUp() {
        // 依赖顺序 = ReportServiceImpl 中 final 字段的声明顺序
        reportService = new ReportServiceImpl(postMapper, userMapper, postService);
        // baseMapper 由 MyBatis-Plus 父类持有，单元测试里手动注入
        ReflectionTestUtils.setField(reportService, "baseMapper", reportMapper);
        // @Value 注入的阈值，没有容器只能反射塞
        ReflectionTestUtils.setField(reportService, "reportThreshold", THRESHOLD);
        // SecurityUtils 是静态工具类，用 Mockito 的静态 mock 接管当前登录用户
        securityUtils = Mockito.mockStatic(SecurityUtils.class);
    }

    @AfterEach
    void tearDown() {
        // 静态 mock 必须关闭，否则会污染同一个 JVM 里的其他测试类
        securityUtils.close();
    }

    // ------------------------------------------------------------ 举报侧

    @Test
    @DisplayName("举报数达到阈值 → 帖子自动转入待审核")
    void reportReachingThresholdMarksPostPending() {
        securityUtils.when(SecurityUtils::getUserId).thenReturn(REPORTER_ID);
        when(postMapper.selectById(POST_ID)).thenReturn(authorPost());
        // 第一次 selectCount 是"是否已举报过"，第二次是"该帖待处理举报数"
        when(reportMapper.selectCount(any())).thenReturn(0L, (long) THRESHOLD);

        reportService.createReport(reportDto(POST_ID, "SPAM"));

        verify(reportMapper).insert(any(Report.class));
        verify(postService).markPending(POST_ID);
    }

    @Test
    @DisplayName("举报数未达阈值 → 帖子保持正常，不做任何状态迁移")
    void reportBelowThresholdKeepsPostNormal() {
        securityUtils.when(SecurityUtils::getUserId).thenReturn(REPORTER_ID);
        when(postMapper.selectById(POST_ID)).thenReturn(authorPost());
        // 差一条：4 < 5
        when(reportMapper.selectCount(any())).thenReturn(0L, THRESHOLD - 1L);

        reportService.createReport(reportDto(POST_ID, "ABUSE"));

        verify(reportMapper).insert(any(Report.class));
        verify(postService, never()).markPending(anyLong());
    }

    @Test
    @DisplayName("不能举报自己的帖子 → 直接拒绝，一条举报都不落库")
    void cannotReportOwnPost() {
        securityUtils.when(SecurityUtils::getUserId).thenReturn(AUTHOR_ID);
        when(postMapper.selectById(POST_ID)).thenReturn(authorPost());

        assertThatThrownBy(() -> reportService.createReport(reportDto(POST_ID, "SPAM")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不能举报自己的帖子");

        verifyNoInteractions(reportMapper);
    }

    @Test
    @DisplayName("重复举报 → 提示已举报过，不再插入第二条")
    void duplicateReportRejected() {
        securityUtils.when(SecurityUtils::getUserId).thenReturn(REPORTER_ID);
        when(postMapper.selectById(POST_ID)).thenReturn(authorPost());
        when(reportMapper.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> reportService.createReport(reportDto(POST_ID, "SPAM")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已经举报过");

        verify(reportMapper, never()).insert(any(Report.class));
    }

    @Test
    @DisplayName("非法举报理由 → 在入口拦住，不产生脏数据")
    void invalidReasonRejected() {
        securityUtils.when(SecurityUtils::getUserId).thenReturn(REPORTER_ID);

        assertThatThrownBy(() -> reportService.createReport(reportDto(POST_ID, "NOT_A_REASON")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("举报理由不合法");

        verifyNoInteractions(postMapper);
    }

    // ------------------------------------------------------------ 审核侧

    @Test
    @DisplayName("判定成立 → 该帖全部待处理举报一次性结案 + 帖子下架")
    void confirmClosesAllPendingReportsAndRemovesPost() {
        securityUtils.when(SecurityUtils::getUserId).thenReturn(ADMIN_ID);
        when(reportMapper.selectById(100L)).thenReturn(pendingReport(100L, POST_ID));

        ReportHandleDTO dto = new ReportHandleDTO();
        dto.setResult(AuditConstants.HANDLE_CONFIRM);
        dto.setRemark("含违规广告");

        reportService.handleReport(100L, dto);

        // 一条 UPDATE 把同帖所有待处理举报标为成立（而不是只更新点的那一条）
        verify(reportMapper, times(1)).update(isNull(), any());
        verify(postService).removeByModeration(POST_ID);
    }

    @Test
    @DisplayName("判定不成立且已无待处理举报 → 帖子恢复上架")
    void rejectRestoresPostWhenNoPendingLeft() {
        securityUtils.when(SecurityUtils::getUserId).thenReturn(ADMIN_ID);
        when(reportMapper.selectById(100L)).thenReturn(pendingReport(100L, POST_ID));
        // 驳回后该帖待处理举报数归零
        when(reportMapper.selectCount(any())).thenReturn(0L);

        ReportHandleDTO dto = new ReportHandleDTO();
        dto.setResult(AuditConstants.HANDLE_REJECT);

        reportService.handleReport(100L, dto);

        verify(postService).restoreFromPending(POST_ID);
        verify(postService, never()).removeByModeration(anyLong());
    }

    @Test
    @DisplayName("判定不成立但仍有其他待处理举报 → 帖子继续隐藏，不能提前放出来")
    void rejectKeepsPostHiddenWhenReportsRemain() {
        securityUtils.when(SecurityUtils::getUserId).thenReturn(ADMIN_ID);
        when(reportMapper.selectById(100L)).thenReturn(pendingReport(100L, POST_ID));
        // 还有 2 条没处理
        when(reportMapper.selectCount(any())).thenReturn(2L);

        ReportHandleDTO dto = new ReportHandleDTO();
        dto.setResult(AuditConstants.HANDLE_REJECT);

        reportService.handleReport(100L, dto);

        verify(postService, never()).restoreFromPending(anyLong());
    }

    @Test
    @DisplayName("已处理的举报不能再次处理 → 防止状态机被反复改写")
    void alreadyHandledReportCannotBeHandledAgain() {
        securityUtils.when(SecurityUtils::getUserId).thenReturn(ADMIN_ID);
        Report handled = pendingReport(100L, POST_ID);
        handled.setStatus(AuditConstants.REPORT_STATUS_CONFIRMED);
        when(reportMapper.selectById(100L)).thenReturn(handled);

        ReportHandleDTO dto = new ReportHandleDTO();
        dto.setResult(AuditConstants.HANDLE_CONFIRM);

        assertThatThrownBy(() -> reportService.handleReport(100L, dto))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已处理");

        verify(postService, never()).removeByModeration(anyLong());
    }

    @Test
    @DisplayName("处理结果只认 CONFIRM / REJECT，其他值一律拒绝")
    void unknownHandleResultRejected() {
        securityUtils.when(SecurityUtils::getUserId).thenReturn(ADMIN_ID);
        when(reportMapper.selectById(100L)).thenReturn(pendingReport(100L, POST_ID));

        ReportHandleDTO dto = new ReportHandleDTO();
        dto.setResult("DELETE");

        assertThatThrownBy(() -> reportService.handleReport(100L, dto))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("处理结果不合法");
    }

    // ------------------------------------------------------------ 测试数据

    private ReportCreateDTO reportDto(Long postId, String reason) {
        ReportCreateDTO dto = new ReportCreateDTO();
        dto.setPostId(postId);
        dto.setReason(reason);
        dto.setDetail("测试举报");
        return dto;
    }

    private Post authorPost() {
        Post post = new Post();
        post.setId(POST_ID);
        post.setUserId(AUTHOR_ID);
        post.setTitle("被举报的帖子");
        post.setStatus(AuditConstants.POST_STATUS_NORMAL);
        return post;
    }

    private Report pendingReport(Long id, Long postId) {
        Report report = new Report();
        report.setId(id);
        report.setPostId(postId);
        report.setReporterId(REPORTER_ID);
        report.setReason("SPAM");
        report.setStatus(AuditConstants.REPORT_STATUS_PENDING);
        return report;
    }
}
