package com.ecommerce.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 下单商品项入参：SKU id + 数量
 */
@Data
public class CreateOrderItemDto {

    /** SKU id */
    @NotNull(message = "商品规格不能为空")
    private Long psid;

    /** 数量 */
    @NotNull(message = "购买数量不能为空")
    @Min(value = 1, message = "购买数量至少为1")
    private Integer cnt;
}
