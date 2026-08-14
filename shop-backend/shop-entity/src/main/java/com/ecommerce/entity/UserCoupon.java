package com.ecommerce.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;

/**
 * 用户持有券实体，对应表 t_user_coupon
 *
 * <p>存"每个用户实际领到的那张券"：领取时间、生效/失效快照、使用状态。
 * uid 一律来自网关注入的请求头 userId，接口入参不接受前端传 uid。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_user_coupon")
public class UserCoupon {

    /** 主键，自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 归属用户 id（来自网关注入的 userId 头） */
    private Long uid;

    /** 优惠券模板 id */
    private Long cid;

    /** 领取时间 */
    private Date getTime;

    /** 生效时间（领券时快照） */
    private Date validStart;

    /** 失效时间（领券时快照） */
    private Date validEnd;

    /** 使用状态：1 未使用 2 已使用 3 作废 */
    private Integer useStatus;

    /** 使用该券的订单 id */
    private String orderId;

    /** 创建时间 */
    private Date createTime;

    /** 更新时间 */
    private Date updateTime;

    private String yl1;
    private String yl2;
}
