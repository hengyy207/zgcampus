package com.zgcampus.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zgcampus.entity.OperationLogRecord;
import org.apache.ibatis.annotations.Mapper;

/**
 * 操作日志 Mapper
 * 只需要 BaseMapper 自带的增删改查，没有额外 SQL
 */
@Mapper
public interface OperationLogMapper extends BaseMapper<OperationLogRecord> {
}