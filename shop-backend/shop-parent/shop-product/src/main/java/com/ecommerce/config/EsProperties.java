package com.ecommerce.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * ES 商品索引同步配置（前缀 shop.es）
 *
 * <p>索引同步是商品模块的本地关注点，不放进 nacos 配置中心（当前 nacos config 已关闭）。</p>
 */
@Component
@ConfigurationProperties(prefix = "shop.es")
public class EsProperties {

    /** 启动时若索引为空，自动把数据库上架商品全量灌入 ES */
    private boolean autoSyncOnStart = true;

    /** 全量同步单批条数 */
    private int batchSize = 500;

    public boolean isAutoSyncOnStart() {
        return autoSyncOnStart;
    }

    public void setAutoSyncOnStart(boolean autoSyncOnStart) {
        this.autoSyncOnStart = autoSyncOnStart;
    }

    public int getBatchSize() {
        return batchSize;
    }

    public void setBatchSize(int batchSize) {
        this.batchSize = batchSize;
    }
}
