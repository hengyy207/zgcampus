package com.zgcampus.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.zgcampus.common.PageResult;
import com.zgcampus.dto.ReportCreateDTO;
import com.zgcampus.dto.ReportHandleDTO;
import com.zgcampus.dto.ReportQueryDTO;
import com.zgcampus.entity.Report;
import com.zgcampus.vo.ReportVO;

/**
 * 内容治理（举报 + 审核）服务
 *
 * 整体是一条"用户举报 → 自动升级 → 管理员判定 → 影响帖子可见性"的闭环，
 * 两个状态机各自独立：
 *   report.status：0 待处理 → 1 举报成立 / 2 举报不成立
 *   post.status  ：0 正常  → 1 待审核 → 0 恢复 / 2 已驳回（同时逻辑删除）
 */
public interface ReportService extends IService<Report> {

    /**
     * 用户举报帖子
     * 同一用户对同一帖子只能举报一次（唯一索引兜底）；
     * 该帖子的待处理举报数达到阈值时，自动把帖子转入待审核
     */
    void createReport(ReportCreateDTO dto);

    /**
     * 后台分页查询举报记录（可按处理状态过滤）
     */
    PageResult<ReportVO> pageReports(ReportQueryDTO dto);

    /**
     * 管理员处理举报
     *
     * @param reportId 举报ID
     * @param dto      result = CONFIRM（成立，帖子按违规删除）/ REJECT（不成立，驳回举报）
     */
    void handleReport(Long reportId, ReportHandleDTO dto);
}
