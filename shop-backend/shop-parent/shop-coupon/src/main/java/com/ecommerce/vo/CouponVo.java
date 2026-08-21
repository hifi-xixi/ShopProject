package com.ecommerce.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 优惠券中心展示对象（VO）
 *
 * <p>只暴露前端需要的字段，把 send_count、create_time、yl1~yl4 等内部字段藏起来；
 * 用 remaining（剩余可领）替代"总数-已发"让前端直接展示。</p>
 */
@Data
public class CouponVo {

    /** 优惠券 id */
    private Long cid;

    /** 券名称 */
    private String name;

    /** 优惠券图片 */
    private String couponPhoto;

    /** 领取方式：1 自动发放(登录奖励券) 2 手动获取 */
    private Integer grantType;

    /** 优惠类型：1 无门槛 2 满减 3 折扣 */
    private Integer couponType;

    /** 满减门槛 */
    private BigDecimal conditionPrice;

    /** 优惠值：满减=减金额，折扣=折数 */
    private BigDecimal discountValue;

    /** 有效期类型：1 固定时间段 2 领取后N天有效 */
    private Integer validType;

    /** 固定时间段-开始 */
    private Date validStart;

    /** 固定时间段-结束 */
    private Date validEnd;

    /** 领取后有效天数 */
    private Integer validDays;

    /** 发放总数，-1 表示不限量 */
    private Integer total;

    /** 剩余可领张数（total=-1 时为 null，表示不限量） */
    private Integer remaining;

    /** 状态：1 上架 2 下架 */
    private Integer status;

    // ===== 以下字段仅登录时由后端根据当前用户计算 =====

    /** 当前用户是否已领取（已领取则按钮置灰） */
    private Boolean claimed;

    /** 当前用户是否满足领取条件（满足才可点领取） */
    private Boolean claimable;

    /** 领取条件：连续登录所需天数（仅登录奖励券） */
    private Integer needLoginDays;

    /** 当前用户已连续登录天数（仅登录奖励券，未登录为 null） */
    private Integer loginStreak;
}
