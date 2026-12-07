package com.zgcampus.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.zgcampus.common.PageResult;
import com.zgcampus.dto.PageQueryDTO;
import com.zgcampus.entity.OperationLogRecord;
import com.zgcampus.mapper.OperationLogMapper;
import com.zgcampus.service.OperationLogService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * 操作日志服务实现
 */
@Slf4j
@Service
public class OperationLogServiceImpl extends ServiceImpl<OperationLogMapper, OperationLogRecord>
        implements OperationLogService {

    /**
     * @Async 指定线程池名字，用的是 AsyncConfig 里定义的 operationLogExecutor。
     * 不指定的话会用 Spring 默认的 SimpleAsyncTaskExecutor —— 那个**不复用线程**，
     * 每次任务新建一个线程，量大时直接把系统压垮。一定要显式指定池子。
     */
    @Async("operationLogExecutor")
    @Override
    public void saveAsync(OperationLogRecord record) {
        // debug 级别：排查"日志到底有没有异步"时把它打开，
        // 线程名应该是 op-log-1 / op-log-2，而不是 http-nio-xxx-exec-N
        // （开法：--logging.level.com.zgcampus.service.impl.OperationLogServiceImpl=debug）
        log.debug("操作日志落库中，当前线程：{}", Thread.currentThread().getName());
        try {
            baseMapper.insert(record);
        } catch (Exception e) {
            // 日志写失败绝不能往外抛：它跑在异步线程里，抛出去只会变成一个没人处理的异常日志
            log.error("操作日志落库失败：operation={}，method={}，原因：{}",
                    record.getOperation(), record.getMethod(), e.getMessage());
        }
    }

    @Override
    public PageResult<OperationLogRecord> pageLogs(PageQueryDTO dto) {
        // 按 id 倒序而不是 create_time 倒序：
        // 同一毫秒写入的多条日志 create_time 完全相同，只按时间排序结果不稳定，
        // 翻页时会出现重复或遗漏（和 ⑤ 评论分页踩的是同一个坑）。
        // id 是自增的，天然唯一且单调递增，最适合做分页排序字段。
        Page<OperationLogRecord> page = baseMapper.selectPage(new Page<>(dto.getPage(), dto.getSize()),
                new LambdaQueryWrapper<OperationLogRecord>()
                        .orderByDesc(OperationLogRecord::getId));
        return PageResult.of(page.getRecords(), page.getTotal(), dto.getPage(), dto.getSize());
    }
}