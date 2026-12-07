package com.zgcampus.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zgcampus.entity.Category;
import org.apache.ibatis.annotations.Mapper;

/**
 * 帖子分类 Mapper
 */
@Mapper
public interface CategoryMapper extends BaseMapper<Category> {
}
