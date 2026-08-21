package com.ecommerce.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 秒杀下单入参
 *
 * <p>uid 不从前端传，一律取网关注入的 userId 请求头，防止越权。</p>
 */
@Data
public class CreateKillOrderDto {

    @NotNull(message = "秒杀活动不能为空")
    private Long activityId;

    @NotNull(message = "请选择收货地址")
    private Long addressId;

    @Min(value = 1, message = "购买数量至少为 1")
    private Integer productCount;

    /** 使用的用户券 id（预留，当前秒杀不参与优惠券抵扣） */
    private Long couponId;
}
