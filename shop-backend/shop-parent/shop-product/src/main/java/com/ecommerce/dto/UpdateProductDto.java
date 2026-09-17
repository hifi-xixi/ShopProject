package com.ecommerce.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 编辑商品入参
 *
 * <p>字段与 {@link CreateProductDto} 完全一致，只多一个 pid，所以直接继承复用，
 * 避免两个 DTO 各自漂移。</p>
 *
 * <p>语义差异：{@code skus} 里<b>带 psid 的是更新、不带的是新增</b>，
 * 且不会删除任何已有 SKU —— 购物车(t_car)和订单明细都引用 psid，删除会造成悬空引用。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class UpdateProductDto extends CreateProductDto {

    /** 要编辑的商品 id */
    @NotNull(message = "缺少商品id")
    private Long pid;
}
