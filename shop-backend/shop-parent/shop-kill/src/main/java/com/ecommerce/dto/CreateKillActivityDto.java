package com.ecommerce.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 创建秒杀活动入参
 *
 * <p>时间用字符串接收（格式 yyyy-MM-dd HH:mm:ss），由 service 统一解析为 Date，
 * 避免前端时间格式与 Jackson 默认格式不匹配。</p>
 */
@Data
public class CreateKillActivityDto {

    @NotBlank(message = "活动名称不能为空")
    private String activityName;

    @NotNull(message = "请选择秒杀商品")
    private Long productStockId;

    @NotNull(message = "秒杀价不能为空")
    private BigDecimal killPrice;

    @NotNull(message = "秒杀数量不能为空")
    @Min(value = 1, message = "秒杀数量至少为 1")
    private Integer killCount;

    @NotNull(message = "每人限购数不能为空")
    @Min(value = 1, message = "每人限购数至少为 1")
    private Integer limitCount;

    /** 活动开始时间，格式 yyyy-MM-dd HH:mm:ss */
    @NotBlank(message = "活动开始时间不能为空")
    private String startTime;

    /** 活动结束时间，格式 yyyy-MM-dd HH:mm:ss */
    @NotBlank(message = "活动结束时间不能为空")
    private String endTime;
}
