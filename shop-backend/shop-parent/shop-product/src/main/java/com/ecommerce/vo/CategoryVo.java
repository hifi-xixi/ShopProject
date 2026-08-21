package com.ecommerce.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 类目树节点（递归）
 *
 * <p>把扁平的 t_category 组装成树形结构返回给前端，前端按层级渲染导航。</p>
 */
@Data
public class CategoryVo {

    /** 类目id */
    private Long cid;

    /** 类目名称 */
    private String cname;

    /** 层级 */
    private Integer clevel;

    /** 父级id */
    private Long pid;

    /** 子类目 */
    private List<CategoryVo> children = new ArrayList<>();
}
