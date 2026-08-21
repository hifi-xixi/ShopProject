package com.ecommerce.service;

import com.ecommerce.vo.CartItemVo;

import java.util.List;

/**
 * 购物车服务
 *
 * <p>读写以 redis hash car:{uid} 为主，{@code CartSyncTask} 定时同步到 t_car 兜底。</p>
 */
public interface ICarService {

    /** 购物车列表（redis 为空时从 t_car 兜底加载并回填） */
    List<CartItemVo> list(Long uid);

    /** 加入购物车：同 SKU 累加，超过库存截断 */
    void add(Long uid, Long psid, Integer cnt);

    /** 更新数量 / 勾选状态：cnt<=0 视为移除 */
    void update(Long uid, Long psid, Integer cnt, Integer selected);

    /** 换规格：把购物车里某个 SKU 换成同款商品的其他 SKU（京东式"换规格"） */
    void changeSpec(Long uid, Long oldPsid, Long newPsid);

    /** 移除购物车中的某个 SKU */
    void delete(Long uid, Long psid);
}
