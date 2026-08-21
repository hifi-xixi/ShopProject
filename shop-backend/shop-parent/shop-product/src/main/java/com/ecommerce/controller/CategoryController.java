package com.ecommerce.controller;

import com.ecommerce.entity.Category;
import com.ecommerce.service.ICategoryService;
import com.ecommerce.util.R;
import com.ecommerce.vo.CategoryVo;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 类目接口
 *
 * <pre>
 * 公开：GET  /shop/category/tree      类目树（redis 缓存 30 分钟）
 * 需登录：POST /shop/category/add     新增类目（新增后清缓存）
 * </pre>
 */
@RestController
@RequestMapping("/shop/category")
public class CategoryController {

    private final ICategoryService categoryService;

    public CategoryController(ICategoryService categoryService) {
        this.categoryService = categoryService;
    }

    /**
     * 类目树：首页/导航用，公开免登录
     */
    @GetMapping("/tree")
    public R<List<CategoryVo>> tree() {
        return R.success(categoryService.tree());
    }

    /**
     * 新增类目（后台用，暂无独立后台，先放这里）
     */
    @PostMapping("/add")
    public R<String> add(@Valid @RequestBody Category category) {
        categoryService.add(category);
        return R.success("添加成功");
    }
}
