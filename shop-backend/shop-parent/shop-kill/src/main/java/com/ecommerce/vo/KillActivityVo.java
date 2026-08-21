package com.ecommerce.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 秒杀活动展示对象
 *
 * <p>状态文案（statusText）与剩余库存（remainingStock）由服务端填充。</p>
 */
@Data
public class KillActivityVo {

    private Long activityId;

    private String activityName;

    /** 秒杀价（单价） */
    private BigDecimal killPrice;

    /** 秒杀库存总数 */
    private Integer killCount;

    /** 每人限购数 */
    private Integer limitCount;

    private Date startTime;

    private Date endTime;

    /** 活动状态：0 未开始 1 进行中 2 已结束 3 已完结 */
    private Integer activityStatus;

    private String statusText;

    /** 剩余秒杀库存（来自 t_kill_stock.stock_total） */
    private Integer remainingStock;
}
