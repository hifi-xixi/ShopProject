package com.ecommerce.ai.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * AI 能力配置（前缀 shop.ai）
 *
 * <p>AI 是商品模块的本地关注点，和 {@code EsProperties} 一样不放进 nacos 配置中心
 * （当前各服务 nacos config 均已关闭）。</p>
 *
 * <p>三个能力各自独立配置、独立降级：智能客服只依赖 DeepSeek Key；
 * 图片生成详情只依赖视觉模型 Key；智能推荐默认用本地 ONNX，不占任何 Key。</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "shop.ai")
public class AiProperties {

    /** AI 总开关：false 时所有 /shop/product/ai/** 接口直接拒绝 */
    private boolean enabled = true;

    private Chat chat = new Chat();

    private Vision vision = new Vision();

    private Embedding embedding = new Embedding();

    private Recommend recommend = new Recommend();

    /**
     * 智能客服配置
     */
    @Data
    public static class Chat {

        /** 系统提示词 */
        private String systemPrompt = "";

        /** 会话记忆保留的最大消息条数 */
        private int memoryMaxMessages = 20;

        /** 会话记忆过期小时数 */
        private int memoryTtlHours = 12;

        /** RAG 召回条数 */
        private int ragTopK = 4;
    }

    /**
     * 视觉模型配置（图片生成商品详情）
     */
    @Data
    public static class Vision {

        private boolean enabled = true;

        private String baseUrl = "https://open.bigmodel.cn/api/paas/v4";

        private String apiKey = "";

        private String model = "glm-4v-flash";

        /**
         * 七牛云空间绑定域名，用于把前端传来的图片 key 拼成完整可访问地址。
         * 必须与前端 utils/config.js 里的 OSS_DOMAIN 保持一致。
         */
        private String ossDomain = "";

        private int timeoutSeconds = 60;

        private int maxTokens = 2048;
    }

    /**
     * 向量化配置
     */
    @Data
    public static class Embedding {

        /** transformers = 本地 ONNX；zhipuai = 智谱在线接口 */
        private String provider = "transformers";

        /** 向量维度，必须与所选模型一致 */
        private int dimensions = 512;

        /** 向量索引名。刻意与全文检索索引 product 分开，两者互不干扰 */
        private String indexName = "product_vector";

        private String modelUri = "classpath:onnx/model.onnx";

        private String tokenizerUri = "classpath:onnx/tokenizer.json";

        private String modelOutputName = "last_hidden_state";

        /** provider=zhipuai 时使用的模型名 */
        private String zhipuaiModel = "embedding-3";
    }

    /**
     * 智能推荐配置
     */
    @Data
    public static class Recommend {

        /** 返回条数 */
        private int topK = 6;

        /** 相似度下限（0 表示不过滤） */
        private double similarityThreshold = 0.5;
    }
}
