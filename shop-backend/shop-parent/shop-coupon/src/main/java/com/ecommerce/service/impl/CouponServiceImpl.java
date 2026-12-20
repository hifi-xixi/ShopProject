package com.ecommerce.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.date.DateUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ecommerce.dto.CreateCouponDto;
import com.ecommerce.entity.Coupon;
import com.ecommerce.entity.UserCoupon;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.mapper.CouponMapper;
import com.ecommerce.mapper.UserCouponMapper;
import com.ecommerce.service.ICouponService;
import com.ecommerce.vo.CouponVo;
import com.ecommerce.vo.LoginRewardStatusVo;
import com.ecommerce.vo.UserCouponVo;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 优惠券服务实现
 *
 * <p>并发安全点（作业重点）：</p>
 * <ul>
 *   <li><b>超发</b>：领取时先拿 redis 分布式锁（setnx）把同一张券的领取串行化，
 *       再靠 <code>send_count &lt; total</code> 的原子 UPDATE 兜底。</li>
 *   <li><b>超领</b>：每人限领数量校验 + 数据库唯一键 (uid,cid) 兜底，两个请求同时领也只成功一个。</li>
 * </ul>
 */
@Service
public class CouponServiceImpl extends ServiceImpl<CouponMapper, Coupon> implements ICouponService {

    private final CouponMapper couponMapper;
    private final UserCouponMapper userCouponMapper;
    private final StringRedisTemplate redisTemplate;

    /** 构造器注入：字段 final + 显式构造，比字段注入好测、不可变 */
    public CouponServiceImpl(CouponMapper couponMapper,
                             UserCouponMapper userCouponMapper,
                             StringRedisTemplate redisTemplate) {
        this.couponMapper = couponMapper;
        this.userCouponMapper = userCouponMapper;
        this.redisTemplate = redisTemplate;
    }

    /** 释放锁的 Lua 脚本：只有 value 等于自己才删，防止误删别人的锁 */
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    /** 连续登录满 N 天发奖励 */
    private static final int LOGIN_REWARD_DAYS = 7;

    // ==================== 添加优惠券 ====================

    @Override
    public void add(CreateCouponDto dto) {
        Coupon coupon = new Coupon();
        BeanUtil.copyProperties(dto, coupon);
        Date now = new Date();
        coupon.setCreateTime(now);
        coupon.setUpdateTime(now);
        if (coupon.getStatus() == null) coupon.setStatus(1);
        if (coupon.getGrantType() == null) coupon.setGrantType(2);
        if (coupon.getGrantScene() == null) coupon.setGrantScene(0);
        if (coupon.getTotal() == null) coupon.setTotal(-1);
        if (coupon.getSendCount() == null) coupon.setSendCount(0);
        if (coupon.getLimitCount() == null) coupon.setLimitCount(1);
        save(coupon);
    }

    // ==================== 优惠券中心 ====================

    @Override
    public IPage<CouponVo> center(int page, int size, Long uid) {
        if (page < 1) {
            page = 1;
        }
        if (size < 1 || size > 100) {
            size = 10;
        }
        Date now = new Date();
        // 连续登录奖励券固定排在列表最前面，并计入总数；手动券随后按 cid 倒序。
        // 两类券合并成一个逻辑列表后再按页切片，避免第一页超长、翻页重复/漏项。
        List<CouponVo> rewardVos = loginRewardCoupons(uid);
        long rewardCount = rewardVos.size();
        long manualTotal = countManualCoupons(now);
        long total = manualTotal + rewardCount;
        long start = (long) (page - 1) * size;
        long end = Math.min(total, start + size);

        long manualStart = Math.max(0, start - rewardCount);
        long manualEnd = Math.min(manualTotal, end - rewardCount);
        List<CouponVo> manualVos = Collections.emptyList();
        if (manualEnd > manualStart) {
            manualVos = manualCoupons(now, manualStart, manualEnd - manualStart)
                    .stream().map(this::toVo).toList();
        }

        List<CouponVo> records = new ArrayList<>();
        for (long logicalIndex = start; logicalIndex < end; logicalIndex++) {
            if (logicalIndex < rewardCount) {
                records.add(rewardVos.get((int) logicalIndex));
            } else {
                int localIndex = (int) (logicalIndex - rewardCount - manualStart);
                records.add(manualVos.get(localIndex));
            }
        }

        Page<CouponVo> result = new Page<>(page, size, total);
        result.setRecords(records);
        return result;
    }

    private long countManualCoupons(Date now) {
        Long count = couponMapper.selectCount(manualCouponWrapper(now));
        return count == null ? 0 : count;
    }

    private List<Coupon> manualCoupons(Date now, long offset, long limit) {
        return couponMapper.selectList(manualCouponWrapper(now)
                .orderByDesc(Coupon::getCid)
                .last("LIMIT " + offset + ", " + limit));
    }

    private LambdaQueryWrapper<Coupon> manualCouponWrapper(Date now) {
        return new LambdaQueryWrapper<Coupon>()
                // 只展示"手动获取"且上架的券
                .eq(Coupon::getGrantType, 2)
                .eq(Coupon::getStatus, 1)
                // 不过滤开始时间：未开始(valid_start 在未来)的券也要展示，让前端标"未开始"；
                // 只排除已彻底结束(valid_end < now)的固定时间段券
                .and(w -> w.eq(Coupon::getValidType, 2)
                        .or(o -> o.isNull(Coupon::getValidType))
                        .or(o -> o.eq(Coupon::getValidType, 1).ge(Coupon::getValidEnd, now)));
    }

    /**
     * 连续登录奖励券（grant_type=1, grant_scene=2）：带条件展示。
     * 连续登录满 {@link #LOGIN_REWARD_DAYS} 天才可领；已领取则置灰；未达标显示还需几天。
     * 未登录时也展示，但 claimable=false（前端显示"登录后领取"置灰）。
     */
    private List<CouponVo> loginRewardCoupons(Long uid) {
        List<Coupon> rewards = couponMapper.selectList(new LambdaQueryWrapper<Coupon>()
                .eq(Coupon::getGrantType, 1)
                .eq(Coupon::getGrantScene, 2)
                .eq(Coupon::getStatus, 1));
        if (rewards.isEmpty()) {
            return Collections.emptyList();
        }
        boolean logged = uid != null;
        int streak = logged ? streakOf(uid) : 0;
        boolean claimed = logged && hasRewarded(uid);
        return rewards.stream().map(c -> {
            CouponVo vo = toVo(c);
            vo.setGrantType(1);
            vo.setNeedLoginDays(LOGIN_REWARD_DAYS);
            vo.setLoginStreak(logged ? streak : null);
            vo.setClaimed(claimed);
            vo.setClaimable(logged && !claimed && streak >= LOGIN_REWARD_DAYS);
            return vo;
        }).toList();
    }

    /**
     * Coupon → CouponVo：total=-1 表示不限量，remaining 置 null；否则算剩余
     */
    private CouponVo toVo(Coupon c) {
        CouponVo vo = new CouponVo();
        BeanUtil.copyProperties(c, vo);
        if (c.getTotal() != null && c.getTotal() != -1 && c.getSendCount() != null) {
            vo.setRemaining(c.getTotal() - c.getSendCount());
        }
        return vo;
    }

    // ==================== 我的优惠券 ====================

    @Override
    public IPage<UserCouponVo> myCoupons(Long uid, int page, int size) {
        if (page < 1) {
            page = 1;
        }
        if (size < 1 || size > 100) {
            size = 10;
        }
        Page<UserCoupon> p = userCouponMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<UserCoupon>()
                        .eq(UserCoupon::getUid, uid)
                        .orderByDesc(UserCoupon::getGetTime));

        // 批量查出对应的券模板，合并成 VO
        List<UserCoupon> records = p.getRecords();
        List<Long> cids = records.stream().map(UserCoupon::getCid).distinct().toList();
        Map<Long, Coupon> couponMap = cids.isEmpty() ? Collections.emptyMap()
                : couponMapper.selectBatchIds(cids).stream()
                        .collect(Collectors.toMap(Coupon::getCid, c -> c));

        List<UserCouponVo> vos = records.stream().map(uc -> {
            UserCouponVo vo = new UserCouponVo();
            BeanUtil.copyProperties(uc, vo);
            Coupon c = couponMap.get(uc.getCid());
            if (c != null) {
                vo.setCouponName(c.getName());
                vo.setCouponType(c.getCouponType());
                vo.setConditionPrice(c.getConditionPrice());
                vo.setDiscountValue(c.getDiscountValue());
            }
            return vo;
        }).toList();

        Page<UserCouponVo> result = new Page<>(p.getCurrent(), p.getSize(), p.getTotal());
        result.setRecords(vos);
        return result;
    }

    // ==================== 领取优惠券 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void claim(Long uid, Long cid) {
        Coupon c = couponMapper.selectById(cid);
        if (c == null) throw new BusinessException("优惠券不存在");
        if (c.getStatus() != null && c.getStatus() == 2) throw new BusinessException("该优惠券已下架");

        // 只有"手动获取"(2) 和 "登录奖励"(1+scene=2) 允许在中心手动领取，其它自动发券不开放领取
        boolean loginReward = c.getGrantType() != null && c.getGrantType() == 1
                && c.getGrantScene() != null && c.getGrantScene() == 2;
        if (c.getGrantType() != null && c.getGrantType() != 2 && !loginReward) {
            throw new BusinessException("该优惠券不能手动领取");
        }

        Date now = new Date();
        // 固定时间段的券要校验领取时间
        if (c.getValidType() != null && c.getValidType() == 1) {
            if (now.before(c.getValidStart()) || now.after(c.getValidEnd())) {
                throw new BusinessException("不在领取时间范围内");
            }
        }

        // 防超领①：判断标准是"是否领取过"，而不是"当前是否持有"。
        // t_user_coupon 的记录用过(use_status=2)/作废(use_status=3)后都不删除，
        // 所以这里不带 use_status 过滤，统计的是该用户历史上领过这张券的次数——
        // 用掉的券自然也不能再来领。
        Long cnt = userCouponMapper.selectCount(new LambdaQueryWrapper<UserCoupon>()
                .eq(UserCoupon::getUid, uid)
                .eq(UserCoupon::getCid, cid));
        int limit = c.getLimitCount() == null ? 1 : c.getLimitCount();
        // limit_count 按"终身限领次数"理解；由于唯一键 (uid,cid) 的限制，>1 实际也不生效，最多 1 张
        if (cnt != null && cnt >= limit) {
            throw new BusinessException("你已经领过这张券了");
        }

        // 登录奖励券额外校验：连续登录满 N 天才可领取
        if (loginReward && streakOf(uid) < LOGIN_REWARD_DAYS) {
            throw new BusinessException("连续登录未满" + LOGIN_REWARD_DAYS + "天，暂不能领取");
        }

        // 防超发①：分布式锁，同一张券的领取串行化
        String lockKey = "coupon:lock:" + cid;
        String lockVal = UUID.randomUUID().toString();
        Boolean locked = redisTemplate.opsForValue().setIfAbsent(lockKey, lockVal, 10, TimeUnit.SECONDS);
        if (!Boolean.TRUE.equals(locked)) {
            throw new BusinessException("手速太快了，请稍后再试");
        }
        try {
            grant(uid, c);
        } finally {
            unlock(lockKey, lockVal);
        }
    }

    // ==================== 注册发新人券 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void grantNewUserCoupon(Long uid) {
        List<Coupon> list = couponMapper.selectList(new LambdaQueryWrapper<Coupon>()
                .eq(Coupon::getGrantType, 1)    // 自动发放
                .eq(Coupon::getGrantScene, 1)   // 新人注册场景
                .eq(Coupon::getStatus, 1));     // 上架
        for (Coupon c : list) {
            grant(uid, c);
        }
    }

    // ==================== 连续登录发奖励 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void loginReward(Long uid) {
        // 只记录连续登录天数；奖励券改在"优惠券中心"手动领取（连续满 N 天才可领）
        recordStreak(uid);
    }

    /**
     * 记录本次登录的连续天数：key = login:streak:{uid}，value = "yyyy-MM-dd,连续天数"。
     * 今天重复登录不累加；昨天登录过则 +1；否则断签归 1。
     */
    private void recordStreak(Long uid) {
        String key = "login:streak:" + uid;
        String val = redisTemplate.opsForValue().get(key);
        String today = LocalDate.now().toString();
        String yesterday = LocalDate.now().minusDays(1).toString();

        int count = 1;
        if (val != null) {
            String[] parts = val.split(",");
            if (parts.length == 2) {
                if (today.equals(parts[0])) {
                    count = parseIntSafe(parts[1]);
                } else if (yesterday.equals(parts[0])) {
                    count = parseIntSafe(parts[1]) + 1;
                }
                // 昨天也没登录 → 断签，count 保持 1
            }
        }
        // 30 天过期（够算连续登录即可）
        redisTemplate.opsForValue().set(key, today + "," + count, 30, TimeUnit.DAYS);
    }

    /**
     * 读取当前用户连续登录天数（redis），没有记录返回 0
     */
    private int streakOf(Long uid) {
        String key = "login:streak:" + uid;
        String val = redisTemplate.opsForValue().get(key);
        if (val != null) {
            String[] parts = val.split(",");
            if (parts.length == 2) {
                return parseIntSafe(parts[1]);
            }
        }
        return 0;
    }

    @Override
    public LoginRewardStatusVo loginRewardStatus(Long uid) {
        // 当前连续天数从 redis 读
        int streak = streakOf(uid);

        // 奖励券名称（取当前上架的第一张）
        List<Coupon> rewards = couponMapper.selectList(new LambdaQueryWrapper<Coupon>()
                .eq(Coupon::getGrantType, 1)
                .eq(Coupon::getGrantScene, 2)
                .eq(Coupon::getStatus, 1));
        String rewardName = rewards.isEmpty() ? "连续登录奖励券" : rewards.get(0).getName();

        LoginRewardStatusVo vo = new LoginRewardStatusVo();
        vo.setStreakDays(streak);
        vo.setTargetDays(LOGIN_REWARD_DAYS);
        vo.setRewardName(rewardName);
        vo.setRewarded(hasRewarded(uid));
        vo.setLeftDays(Boolean.TRUE.equals(vo.getRewarded()) ? 0 : Math.max(0, LOGIN_REWARD_DAYS - streak));
        return vo;
    }

    /**
     * 该用户是否已领过连续登录奖励（grant_scene=2 的券里任意一张）
     *
     * <p>判断标准是"是否领过"，不是"当前是否持有"：领过之后无论券是否已用，
     * t_user_coupon 记录都在，所以这里查的就是历史领取记录——保证活动只能触发一次。</p>
     */
    private boolean hasRewarded(Long uid) {
        List<Coupon> rewards = couponMapper.selectList(new LambdaQueryWrapper<Coupon>()
                .eq(Coupon::getGrantType, 1)
                .eq(Coupon::getGrantScene, 2));
        if (rewards.isEmpty()) {
            return true; // 没配置奖励券，视为活动已结束，不再尝试发放
        }
        List<Long> cids = rewards.stream().map(Coupon::getCid).toList();
        Long cnt = userCouponMapper.selectCount(new LambdaQueryWrapper<UserCoupon>()
                .eq(UserCoupon::getUid, uid)
                .in(UserCoupon::getCid, cids));
        return cnt != null && cnt > 0;
    }

    // ==================== 还原优惠券（订单取消/超时关单） ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void restoreCoupon(Long userCouponId) {
        int rows = userCouponMapper.update(null, new LambdaUpdateWrapper<UserCoupon>()
                .eq(UserCoupon::getId, userCouponId)
                .eq(UserCoupon::getUseStatus, 2)
                .set(UserCoupon::getUseStatus, 1)
                .set(UserCoupon::getOrderId, null)
                .set(UserCoupon::getUpdateTime, new Date()));
        if (rows == 0) {
            log.warn("优惠券未在使用中，无需还原 userCouponId=" + userCouponId);
        } else {
            log.debug("优惠券已还原为未使用 userCouponId=" + userCouponId);
        }
    }

    /**
     * 安全解析 redis 里的数字，防止脏数据导致 NumberFormatException
     */
    private int parseIntSafe(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    // ==================== 私有方法 ====================

    /**
     * 实际发放一张券：原子扣减可发库存 + 生成用户持有券记录（有效期做快照）
     *
     * <p>防超发②：<code>incrSendCount</code> 的 WHERE 里带 <code>send_count &lt; total</code>，
     * 并发时只有一个请求能成功扣减。</p>
     * <p>防超领②：insert 撞唯一键 (uid,cid) 会抛 DuplicateKeyException，
     * 由全局异常处理返回"已经领过"，事务回滚上面已扣的库存。</p>
     */
    private void grant(Long uid, Coupon c) {
        Date now = new Date();

        int rows = couponMapper.incrSendCount(c.getCid());
        if (rows == 0) throw new BusinessException("优惠券已被抢完了");

        UserCoupon uc = new UserCoupon();
        uc.setUid(uid);
        uc.setCid(c.getCid());
        uc.setGetTime(now);
        // 有效期快照：固定时间段直接用模板时间；领取后N天从领取时刻起算
        if (c.getValidType() != null && c.getValidType() == 1) {
            uc.setValidStart(c.getValidStart());
            uc.setValidEnd(c.getValidEnd());
        } else {
            uc.setValidStart(now);
            uc.setValidEnd(DateUtil.offsetDay(now, c.getValidDays() == null ? 0 : c.getValidDays()));
        }
        uc.setUseStatus(1);
        uc.setCreateTime(now);
        uc.setUpdateTime(now);

        userCouponMapper.insert(uc);
    }

    /**
     * 释放分布式锁：value 对得上才删（防止 A 超时后 B 拿锁，A 的 finally 把 B 的锁误删）
     */
    private void unlock(String key, String value) {
        redisTemplate.execute(UNLOCK_SCRIPT, Collections.singletonList(key), value);
    }
}
