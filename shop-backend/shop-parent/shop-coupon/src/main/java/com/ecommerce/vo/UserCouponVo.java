package com.ecommerce.vo;

import com.ecommerce.entity.UserCoupon;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

/**
 * "我的优惠券"展示对象：用户持有的券 + 对应模板的部分信息
 *
 * <p>前端要展示券名称、优惠规则、有效期、使用状态，这些字段一半在
 * {@link UserCoupon}、一半在 t_coupon，查询后合并到这里返回。</p>
 */
@Data
public class UserCouponVo {

    // ===== 用户持有券信息（t_user_coupon）=====
    private Long id;
    private Long uid;
    private Long cid;
    private Date getTime;
    private Date validStart;
    private Date validEnd;
    private Integer useStatus;
    private String orderId;

    // ===== 券模板信息（t_coupon）=====
    private String couponName;
    private Integer couponType;
    private BigDecimal conditionPrice;
    private BigDecimal discountValue;
}
