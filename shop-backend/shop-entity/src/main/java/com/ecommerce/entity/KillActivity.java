package com.ecommerce.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 秒杀活动实体，对应表 t_kill_activity
 *
 * <p>秒杀是一个独立的高并发购买场景：单独活动、单独库存、单独订单。
 * 活动关联一个 SKU（t_product_stock.psid），秒杀价、秒杀库存、每人限购数都独立于原商品。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_kill_activity")
public class KillActivity {

    /** 活动 id，自增 */
    @TableId(type = IdType.AUTO)
    private Long activityId;

    /** 活动名称 */
    private String activityName;

    /** 关联 SKU（t_product_stock.psid） */
    private Long productStockId;

    /** 秒杀价（单价） */
    private BigDecimal killPrice;

    /** 秒杀库存总数 */
    private Integer killCount;

    /** 每人限购数 */
    private Integer limitCount;

    /** 活动开始时间 */
    private Date startTime;

    /** 活动结束时间 */
    private Date endTime;

    /** 活动状态：0 未开始 1 进行中 2 已结束 3 已完结 */
    private Integer activityStatus;

    /** 创建时间 */
    private Date createTime;

    /** 更新时间 */
    private Date updateTime;

    private String yl1;
    private String yl2;
}
