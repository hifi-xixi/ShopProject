package com.ecommerce.vo;

import lombok.Data;

/**
 * 连续登录活动状态（前端首页横幅用）
 *
 * <p>告诉前端：用户连续登录到第几天、距领奖还差几天、是否已经领过奖。
 * 活动每人只触发一次，领过之后 rewarded=true，前端显示"已完成"。</p>
 */
@Data
public class LoginRewardStatusVo {

    /** 当前连续登录天数 */
    private Integer streakDays;

    /** 目标天数（默认 7） */
    private Integer targetDays;

    /** 是否已领取过奖励（只能领一次） */
    private Boolean rewarded;

    /** 奖励券名称 */
    private String rewardName;

    /** 还差几天领奖（已完成时为 0） */
    private Integer leftDays;
}
