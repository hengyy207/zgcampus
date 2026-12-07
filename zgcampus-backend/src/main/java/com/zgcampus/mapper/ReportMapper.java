package com.zgcampus.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zgcampus.entity.Report;
import org.apache.ibatis.annotations.Mapper;

/**
 * 举报表 Mapper
 * 继承 BaseMapper 后，单表 CRUD、条件构造、分页都不需要写 SQL
 */
@Mapper
public interface ReportMapper extends BaseMapper<Report> {
}
