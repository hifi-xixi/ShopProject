package com.ecommerce.controller;

import com.ecommerce.dto.CreateKillActivityDto;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.service.IKillActivityService;
import com.ecommerce.util.R;
import com.ecommerce.vo.KillActivityVo;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 秒杀活动接口
 *
 * <pre>
 * POST /shop/kill/activity/add   创建秒杀活动（需登录，网关注入 userId）
 * GET  /shop/kill/activity/list  活动列表（公开浏览，网关白名单放行）
 * </pre>
 */
@RestController
@RequestMapping("/shop/kill/activity")
public class KillActivityController {

    private final IKillActivityService activityService;

    public KillActivityController(IKillActivityService activityService) {
        this.activityService = activityService;
    }

    /**
     * 创建秒杀活动
     */
    @PostMapping("/add")
    public R<Long> add(@RequestHeader(value = "userId", required = false) Long uid,
                       @Valid @RequestBody CreateKillActivityDto dto) {
        currentUid(uid);
        return R.success(activityService.add(dto));
    }

    /**
     * 秒杀活动列表（公开）
     */
    @GetMapping("/list")
    public R<List<KillActivityVo>> list() {
        return R.success(activityService.list());
    }

    private Long currentUid(Long uid) {
        if (uid == null) {
            throw new BusinessException("未登录或登录已过期");
        }
        return uid;
    }
}
