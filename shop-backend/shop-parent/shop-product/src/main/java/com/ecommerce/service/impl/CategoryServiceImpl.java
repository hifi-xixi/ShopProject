package com.ecommerce.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ecommerce.entity.Category;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.mapper.CategoryMapper;
import com.ecommerce.service.ICategoryService;
import com.ecommerce.vo.CategoryVo;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 类目服务实现
 *
 * <p>类目是高频读、低频写的数据：树形结果缓存到 redis(key=category:tree) 30 分钟，
 * 首页/导航直接读缓存，新增/修改类目时删缓存强制刷新。</p>
 */
@Service
public class CategoryServiceImpl extends ServiceImpl<CategoryMapper, Category> implements ICategoryService {

    private static final String TREE_KEY = "category:tree";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public CategoryServiceImpl(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public List<CategoryVo> tree() {
        // ① 命中缓存直接返回
        String cached = redisTemplate.opsForValue().get(TREE_KEY);
        if (cached != null) {
            try {
                return objectMapper.readValue(cached, new TypeReference<List<CategoryVo>>() {});
            } catch (Exception e) {
                // 反序列化失败就当缓存失效，走重新构建
            }
        }

        // ② 全量查出，内存里按 pid 分组组装树（类目量小，全量没问题）
        List<Category> all = list();
        Map<Long, List<Category>> byPid = all.stream().collect(Collectors.groupingBy(Category::getPid));

        List<CategoryVo> roots = all.stream()
                .filter(c -> c.getPid() == null || c.getPid() == 0)
                .map(c -> toVo(c, byPid))
                .toList();

        // ③ 写缓存 30 分钟
        try {
            redisTemplate.opsForValue().set(TREE_KEY, objectMapper.writeValueAsString(roots), 30, TimeUnit.MINUTES);
        } catch (Exception e) {
            // 缓存写失败不影响响应
        }
        return roots;
    }

    @Override
    public void add(Category category) {
        if (category.getCname() == null || category.getCname().isBlank()) {
            throw new BusinessException("类目名称不能为空");
        }
        if (category.getPid() != null && category.getPid() != 0) {
            Category parent = getById(category.getPid());
            if (parent == null) {
                throw new BusinessException("父级类目不存在");
            }
            category.setClevel(parent.getClevel() == null ? 2 : parent.getClevel() + 1);
        } else {
            category.setPid(0L);
            category.setClevel(1);
        }
        Date now = new Date();
        category.setCreateTime(now);
        category.setUpdateTime(now);
        save(category);
        // 类目变了，清缓存
        redisTemplate.delete(TREE_KEY);
    }

    /**
     * Category → CategoryVo，并递归填充 children
     */
    private CategoryVo toVo(Category c, Map<Long, List<Category>> byPid) {
        CategoryVo vo = new CategoryVo();
        BeanUtil.copyProperties(c, vo);
        List<Category> children = byPid.get(c.getCid());
        if (children != null) {
            vo.setChildren(children.stream().map(ch -> toVo(ch, byPid)).toList());
        }
        return vo;
    }
}
