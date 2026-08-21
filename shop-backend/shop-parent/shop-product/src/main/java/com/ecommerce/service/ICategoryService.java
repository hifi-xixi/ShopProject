package com.ecommerce.service;

import com.ecommerce.entity.Category;
import com.ecommerce.vo.CategoryVo;

import java.util.List;

/**
 * 类目服务：树形查询（redis 缓存）+ 新增
 */
public interface ICategoryService {

    /** 类目树（根类目开始，递归组装），redis 缓存 30 分钟 */
    List<CategoryVo> tree();

    /** 新增类目，新增后清除缓存 */
    void add(Category category);
}
