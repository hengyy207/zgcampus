package com.zgcampus.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zgcampus.entity.LikeRecord;
import org.apache.ibatis.annotations.Mapper;

/**
 * 点赞记录 Mapper
 */
@Mapper
public interface LikeRecordMapper extends BaseMapper<LikeRecord> {
}
