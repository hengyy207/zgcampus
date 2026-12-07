package com.zgcampus.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zgcampus.entity.User;
import org.apache.ibatis.annotations.Mapper;

/**
 * 用户 Mapper，继承 BaseMapper 后自带单表 CRUD
 */
@Mapper
public interface UserMapper extends BaseMapper<User> {
}
