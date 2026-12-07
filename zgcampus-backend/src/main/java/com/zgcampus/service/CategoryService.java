package com.zgcampus.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.zgcampus.entity.Category;
import com.zgcampus.vo.CategoryVO;

import java.util.List;

/**
 * 帖子分类服务接口
 */
public interface CategoryService extends IService<Category> {

    /**
     * 查询所有分类
     */
    List<CategoryVO> listAll();
}
