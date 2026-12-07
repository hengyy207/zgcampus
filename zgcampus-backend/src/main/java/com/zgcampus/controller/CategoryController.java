package com.zgcampus.controller;

import com.zgcampus.common.Result;
import com.zgcampus.service.CategoryService;
import com.zgcampus.vo.CategoryVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 帖子分类接口
 */
@Tag(name = "分类模块", description = "查询帖子分类")
@RestController
@RequestMapping("/category")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;

    @Operation(summary = "查询所有分类")
    @GetMapping("/list")
    public Result<List<CategoryVO>> listCategories() {
        return Result.success(categoryService.listAll());
    }
}
