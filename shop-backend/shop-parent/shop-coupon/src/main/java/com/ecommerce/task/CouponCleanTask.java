package com.ecommerce.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ecommerce.entity.UserCoupon;
import com.ecommerce.mapper.UserCouponMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;

/**
 * 过期优惠券清理定时任务
 *
 * <p>「我的优惠券」里已过期的未使用券会一直显示，标为"已过期"；
 * 为不堆积，这里每天凌晨清理一次：过期超过 {@link #KEEP_DAYS} 天的未使用券直接删除。
 * 已使用/已作废的券保留做历史记录，不删。</p>
 */
@Slf4j
@Component
public class CouponCleanTask {

    /** 过期后保留天数（期间前端显示"已过期"） */
    private static final int KEEP_DAYS = 7;

    private final UserCouponMapper userCouponMapper;

    public CouponCleanTask(UserCouponMapper userCouponMapper) {
        this.userCouponMapper = userCouponMapper;
    }

    /**
     * 每天凌晨 3 点执行
     */
    @Scheduled(cron = "0 0 3 * * *")
    public void cleanExpired() {
        try {
            // 阈值 = 现在 - 7 天：valid_end 早于它的未使用券，删除
            Date threshold = Date.from(Instant.now().minus(KEEP_DAYS, ChronoUnit.DAYS));
            int rows = userCouponMapper.delete(new LambdaQueryWrapper<UserCoupon>()
                    .eq(UserCoupon::getUseStatus, 1)
                    .lt(UserCoupon::getValidEnd, threshold));
            if (rows > 0) {
                log.info("清理过期未使用优惠券 {} 条（过期超过 {} 天）", rows, KEEP_DAYS);
            }
        } catch (Exception e) {
            log.error("清理过期优惠券失败", e);
        }
    }
}
