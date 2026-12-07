package com.zgcampus.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.zgcampus.common.PageResult;
import com.zgcampus.dto.PageQueryDTO;
import com.zgcampus.entity.OperationLogRecord;

/**
 * 操作日志服务
 */
public interface OperationLogService extends IService<OperationLogRecord> {

    /**
     * 异步保存一条操作日志
     *
     * 为什么单独抽成一个 Service 而不是写成切面里的私有方法：
     * @Async 是靠 Spring 代理实现的，**类内部 self 调用会绕过代理，异步不生效**。
     * 切面调的是另一个 bean 的方法，才会真正走到代理、真正异步。
     * 这是 @Async 最常见的坑，没有之一。
     */
    void saveAsync(OperationLogRecord record);

    /**
     * 分页查询操作日志（管理员）
     */
    PageResult<OperationLogRecord> pageLogs(PageQueryDTO dto);
}