package com.ecommerce.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;

/**
 * 秒杀库存实体，对应表 t_kill_stock
 *
 * <p>秒杀库存独立于原 SKU 库存：建活动时从原 SKU 库存预留 kill_count 到秒杀库存，
 * 抢购时扣的是秒杀库存；活动结束后剩余秒杀库存回补原 SKU。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_kill_stock")
public class KillStock {

    /** 主键，自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 活动 id（唯一） */
    private Long activityId;

    /** 秒杀剩余库存 */
    private Integer stockTotal;

    /** 创建时间 */
    private Date createTime;

    /** 更新时间 */
    private Date updateTime;

    private String yl1;
    private String yl2;
}
