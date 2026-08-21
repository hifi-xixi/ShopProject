package com.ecommerce.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ecommerce.config.EsProperties;
import com.ecommerce.document.ProductDocument;
import com.ecommerce.entity.Product;
import com.ecommerce.mapper.ProductMapper;
import com.ecommerce.service.IProductIndexService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.IndexOperations;
import org.springframework.data.elasticsearch.core.mapping.IndexCoordinates;
import org.springframework.data.elasticsearch.core.query.Query;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * ES 商品索引维护实现
 *
 * <p>启动时（ApplicationRunner）自动建索引，若索引为空按配置全量同步上架商品。
 * 对 ES 的一切写操作都不允许影响主流程：异常只记日志，搜索接口据此降级数据库。</p>
 */
@Slf4j
@Service
public class ProductIndexServiceImpl implements IProductIndexService, ApplicationRunner {

    private final ProductMapper productMapper;
    private final ElasticsearchOperations operations;
    private final EsProperties esProperties;

    public ProductIndexServiceImpl(ProductMapper productMapper,
                                   ElasticsearchOperations operations,
                                   EsProperties esProperties) {
        this.productMapper = productMapper;
        this.operations = operations;
        this.esProperties = esProperties;
    }

    @Override
    @Order(20)
    public void run(ApplicationArguments args) {
        try {
            ensureIndex();
            if (esProperties.isAutoSyncOnStart() && isIndexEmpty()) {
                int n = syncAll();
                log.info("ES 商品索引为空，启动自动全量同步完成，共 {} 条", n);
            } else {
                log.info("ES 商品索引已就绪");
            }
        } catch (Exception e) {
            // 索引失败绝不能拖垮服务启动，搜索接口会自动降级 DB
            log.error("ES 索引初始化失败，搜索将降级数据库（不影响服务启动），原因：{}", e.getMessage());
        }
    }

    @Override
    public void ensureIndex() {
        IndexOperations indexOps = operations.indexOps(ProductDocument.class);
        if (!indexOps.exists()) {
            indexOps.create();
            log.info("已创建 ES 商品索引 product");
        }
    }

    @Override
    public int syncAll() {
        int total = 0;
        long page = 1;
        int size = Math.max(1, esProperties.getBatchSize());
        while (true) {
            Page<Product> db = productMapper.selectPage(new Page<>(page, size),
                    new LambdaQueryWrapper<Product>().eq(Product::getStatus, 1));
            List<Product> rows = db.getRecords();
            if (rows == null || rows.isEmpty()) {
                break;
            }
            operations.save(rows.stream().map(ProductDocument::from).toList());
            total += rows.size();
            if (rows.size() < size) {
                break;
            }
            page++;
        }
        log.info("ES 商品全量同步完成，共 {} 条", total);
        return total;
    }

    @Override
    public void syncOne(Long pid) {
        Product p = productMapper.selectById(pid);
        if (p == null || p.getStatus() == null || p.getStatus() != 1) {
            delete(pid);
            return;
        }
        operations.save(ProductDocument.from(p));
    }

    @Override
    public void delete(Long pid) {
        operations.delete(String.valueOf(pid), ProductDocument.class);
    }

    @Override
    public boolean isIndexEmpty() {
        return operations.count(Query.findAll(), ProductDocument.class) == 0;
    }
}
