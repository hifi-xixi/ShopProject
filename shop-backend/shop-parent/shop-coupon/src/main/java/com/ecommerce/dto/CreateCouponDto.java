package com.ecommerce.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 添加优惠券入参（DTO）
 *
 * <p>用 DTO 接收请求体而不是直接收实体：客户端只能改这里声明的字段，
 * 不能往实体里塞 create_time、send_count、yl1~yl4 等内部字段。
 * 带 Bean Validation 注解，非法参数在 Controller 层就被拦住。</p>
 */
@Data
public class CreateCouponDto {

    /** 券名称 */
    @NotBlank(message = "请填写优惠券名称")
    private String name;

    /** 优惠券图片（七牛 key） */
    private String couponPhoto;

    /** 优惠类型：1 无门槛 2 满减 3 折扣 */
    @NotNull(message = "请选择优惠类型")
    private Integer couponType;

    /** 发放主体：1 平台 2 商铺 */
    private Integer publishType;

    /** 发放单位编号：平台=0，商铺=商铺id */
    private Long publishId;

    /** 领取方式：1 自动发放 2 手动获取 */
    private Integer grantType;

    /** 发放场景：0 无(手动) 1 新人注册 2 连续登录奖励 */
    private Integer grantScene;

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

    /** 发放总数，-1 无限 */
    private Integer total;

    /** 每人限领数量 */
    private Integer limitCount;

    /** 状态：1 上架 2 下架 */
    private Integer status;
}
