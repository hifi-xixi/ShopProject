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
 * 优惠券模板实体，对应表 t_coupon
 *
 * <p>存"券是什么"：优惠规则、有效期规则、库存、发放主体、领取方式。
 * 一张模板对应所有用户，用户领到的是 {@link UserCoupon}。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_coupon")
public class Coupon {

    /** 主键，自增 */
    @TableId(type = IdType.AUTO)
    private Long cid;

    /** 券名称，如 新人满100-20 */
    private String name;

    /** 优惠券图片（七牛 key） */
    private String couponPhoto;

    /** 优惠类型：1 无门槛 2 满减 3 折扣 */
    private Integer couponType;

    /** 发放主体：1 平台 2 商铺 */
    private Integer publishType;

    /** 发放单位编号：平台=0，商铺=商铺id */
    private Long publishId;

    /** 领取方式：1 自动发放 2 手动获取 */
    private Integer grantType;

    /** 发放场景：0 无(手动) 1 新人注册自动发 2 连续登录奖励 */
    private Integer grantScene;

    /** 满减门槛：满X元可用 */
    private BigDecimal conditionPrice;

    /** 优惠值：满减=减金额，折扣=折数(如95=9.5折) */
    private BigDecimal discountValue;

    /** 有效期类型：1 固定时间段 2 领取后N天有效 */
    private Integer validType;

    /** 固定时间段-开始（valid_type=1） */
    private Date validStart;

    /** 固定时间段-结束（valid_type=1） */
    private Date validEnd;

    /** 领取后有效天数（valid_type=2） */
    private Integer validDays;

    /** 发放总数，-1 表示无限 */
    private Integer total;

    /** 已发放数量 */
    private Integer sendCount;

    /** 每人限领数量 */
    private Integer limitCount;

    /** 状态：1 上架 2 下架 */
    private Integer status;

    /** 创建时间 */
    private Date createTime;

    /** 更新时间 */
    private Date updateTime;

    private String yl1;
    private String yl2;
    private String yl3;
    private String yl4;
}
