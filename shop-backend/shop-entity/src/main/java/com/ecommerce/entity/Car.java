package com.ecommerce.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;

/**
 * 购物车实体，对应表 t_car
 *
 * <p>购物车读写以 redis 为主（hash car:{uid}），本表由定时任务 {@code CartSyncTask} 兜底同步，
 * 防止 redis 数据丢失。uid 一律来自网关注入的 userId 请求头。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_car")
public class Car {

    /** 主键，自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 用户id（来自网关注入的 userId 头） */
    private Long userId;

    /** SKU id */
    private Long psid;

    /** 数量 */
    private Integer cnt;

    /** 是否勾选结算：0 否 1 是 */
    private Integer selected;

    /** 创建时间 */
    private Date createTime;

    /** 更新时间 */
    private Date updateTime;

    private String yl1;
    private String yl2;
}
