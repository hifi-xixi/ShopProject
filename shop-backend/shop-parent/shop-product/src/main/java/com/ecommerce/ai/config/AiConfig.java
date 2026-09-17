package com.ecommerce.ai.config;

import com.ecommerce.ai.memory.RedisChatMemory;
import com.ecommerce.ai.tool.ProductAiTools;
import com.ecommerce.mapper.ProductMapper;
import com.ecommerce.mapper.ProductStockMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.elasticsearch.client.RestClient;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.document.MetadataMode;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.transformers.TransformersEmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.elasticsearch.ElasticsearchVectorStore;
import org.springframework.ai.vectorstore.elasticsearch.ElasticsearchVectorStoreOptions;
import org.springframework.ai.vectorstore.elasticsearch.SimilarityFunction;
import org.springframework.ai.zhipuai.ZhiPuAiChatModel;
import org.springframework.ai.zhipuai.ZhiPuAiChatOptions;
import org.springframework.ai.zhipuai.ZhiPuAiEmbeddingModel;
import org.springframework.ai.zhipuai.ZhiPuAiEmbeddingOptions;
import org.springframework.ai.zhipuai.api.ZhiPuAiApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import reactor.core.scheduler.Schedulers;

import java.time.Duration;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * AI 能力装配
 *
 * <p>这里刻意「手写 Bean」而不是全靠 starter 自动装配，原因是本模块引入了
 * deepseek + zhipuai 两个 provider，两边的自动装配都想产出 {@code ChatModel}，
 * 靠 {@code spring.ai.model.chat=deepseek} 指定唯一提供方后，智谱那一个在这里手工构造，
 * 只服务于「图片生成商品详情」的视觉场景，不参与 {@code ChatModel} 的 Bean 竞争。</p>
 *
 * <p><b>全部重资源 Bean 都是 {@code @Lazy}</b>：向量模型要下载 ONNX 文件、
 * ES 向量库建索引需要先确定维度，若在启动期完成，一旦模型文件缺失或 ES 不可用，
 * 整个商品服务都起不来。改成懒加载后，这些失败只会在真正调用 AI 接口时暴露成可读的业务异常，
 * 商品浏览/搜索/下单等主链路完全不受影响。</p>
 */
@Slf4j
@Configuration
@EnableAsync
public class AiConfig {

    /**
     * 向量化专用线程池
     *
     * <p>不让它用默认的 {@code SimpleAsyncTaskExecutor}：那个每次调用都新建线程、无上限，
     * 商品批量导入时会瞬间打出大量线程。这里用有界队列 + 调用方阻塞（CallerRunsPolicy），
     * 压力大时退化为同步执行，至少保证任务不丢。</p>
     *
     * <p><b>已知副作用（当前无害，改动时要留意）</b>：这两个 {@code ThreadPoolTaskExecutor} Bean
     * 会让 Boot 的 {@code TaskExecutionAutoConfiguration}（{@code @ConditionalOnMissingBean(Executor.class)}）
     * 不再创建默认的 {@code applicationTaskExecutor}。也就是说，将来任何<b>没写执行器名</b>的
     * {@code @Async} 会退回无上限的 {@code SimpleAsyncTaskExecutor}。目前全项目除本包外没有
     * 其他 {@code @Async}，也没有用 MVC 异步，所以没有实际影响；真要加的时候记得指定执行器名。</p>
     */
    @Bean("aiTaskExecutor")
    public ThreadPoolTaskExecutor aiTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("ai-vector-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }

    /**
     * 客服 SSE 流式输出专用线程池
     *
     * <p>SSE 会占住一个线程直到回答结束，所以和向量化分池，避免客服把向量化任务饿死。</p>
     */
    @Bean("aiChatExecutor")
    public ThreadPoolTaskExecutor aiChatExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(16);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("ai-chat-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        return executor;
    }

    /**
     * 智能客服 ChatClient（DeepSeek）
     *
     * <p>DeepSeek 由 starter 自动装配成唯一的 {@code ChatModel}（见 application.yml 的
     * {@code spring.ai.model.chat=deepseek}），这里只负责挂上 Redis 会话记忆。</p>
     *
     * <p>刻意<b>不</b>设 {@code defaultSystem}：系统提示词要按轮拼接 RAG 检索结果，
     * 由调用方每轮通过 {@code .system(...)} 显式传入，语义最清晰（避免与 default 的覆盖/叠加歧义）。</p>
     */
    @Bean
    public ChatClient customerServiceChatClient(ChatModel chatModel,
                                               ChatMemory chatMemory) {
        return ChatClient.builder(chatModel)
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory)
                        // 流式回答时，advisor 需要一个调度器把逐个 token 聚合成完整回复再落记忆；
                        // 不指定的话流式对话的「客服回答」不会进会话历史，多轮上下文就断了
                        .scheduler(Schedulers.boundedElastic())
                        .build())
                .build();
    }

    /**
     * 客服的「商品类」工具（单例：内部只依赖 Mapper，无用户态）
     *
     * <p>注意与订单工具的差别：订单工具必须按请求新建并绑定 uid，所以不在这里注册成 Bean。</p>
     */
    @Bean
    public ProductAiTools productAiTools(ProductMapper productMapper,
                                        ProductStockMapper stockMapper,
                                        ObjectMapper objectMapper) {
        return new ProductAiTools(productMapper, stockMapper, objectMapper);
    }

    /**
     * 客服会话记忆（Redis 持久化，多实例/重启不丢）
     */
    @Bean
    public ChatMemory chatMemory(StringRedisTemplate redisTemplate,
                                 ObjectMapper objectMapper,
                                 AiProperties props) {
        return new RedisChatMemory(redisTemplate,
                objectMapper,
                props.getChat().getMemoryMaxMessages(),
                Duration.ofHours(props.getChat().getMemoryTtlHours()));
    }

    /**
     * 视觉 ChatClient（智谱 GLM-4V），只用于「图片 → 商品详情」
     *
     * <p>懒加载 + 构造时不校验 Key：没配 Key 也能正常启动，
     * 由调用方 {@code AiProductServiceImpl} 在使用前给出「请配置 ZHIPU_API_KEY」的明确提示。</p>
     */
    @Bean
    @Lazy
    public ChatClient visionChatClient(AiProperties props) {
        AiProperties.Vision v = props.getVision();
        ZhiPuAiApi api = ZhiPuAiApi.builder()
                .baseUrl(v.getBaseUrl())
                .apiKey(v.getApiKey())
                .build();
        ZhiPuAiChatOptions options = ZhiPuAiChatOptions.builder()
                .model(v.getModel())
                .maxTokens(v.getMaxTokens())
                .temperature(0.7)
                .build();
        return ChatClient.builder(new ZhiPuAiChatModel(api, options)).build();
    }

    /**
     * 向量化模型。两种实现二选一：
     * <ul>
     *   <li>{@code transformers}：本地 ONNX 进程内推理，零成本零 Key，缓存到磁盘后离线可用</li>
     *   <li>{@code zhipuai}：智谱在线 embedding，复用视觉那个 Key，免下载模型文件，按量计费</li>
     * </ul>
     *
     * <p>注意：{@link TransformersEmbeddingModel} 是 {@code InitializingBean}，
     * 模型文件的下载发生在 {@code afterPropertiesSet()}，也就是本 Bean 被真正创建的那一刻。
     * 这里不手动调用它——Spring 会调；配合 {@code @Lazy}，下载被推迟到首次使用。</p>
     */
    @Bean
    @Lazy
    public EmbeddingModel embeddingModel(AiProperties props) {
        AiProperties.Embedding e = props.getEmbedding();
        if ("zhipuai".equalsIgnoreCase(e.getProvider())) {
            AiProperties.Vision v = props.getVision();
            ZhiPuAiApi api = ZhiPuAiApi.builder()
                    .baseUrl(v.getBaseUrl())
                    .apiKey(v.getApiKey())
                    .build();
            ZhiPuAiEmbeddingOptions options = ZhiPuAiEmbeddingOptions.builder()
                    .model(e.getZhipuaiModel())
                    .build();
            return new ZhiPuAiEmbeddingModel(api, MetadataMode.EMBED, options);
        }

        TransformersEmbeddingModel model = new TransformersEmbeddingModel();
        model.setModelResource(e.getModelUri());
        model.setTokenizerResource(e.getTokenizerUri());
        model.setModelOutputName(e.getModelOutputName());
        return model;
    }

    /**
     * ES 向量库，独立索引（默认 {@code product_vector}），与全文检索的 {@code product} 索引无关
     *
     * <p>维度在这里显式传入（而不是让 Spring AI 去问 EmbeddingModel），
     * 好处是建索引这一步不会触发模型加载，索引结构只由配置决定。</p>
     */
    @Bean
    @Lazy
    public VectorStore vectorStore(RestClient restClient,
                                   EmbeddingModel embeddingModel,
                                   AiProperties props) {
        AiProperties.Embedding e = props.getEmbedding();
        ElasticsearchVectorStoreOptions options = new ElasticsearchVectorStoreOptions();
        options.setIndexName(e.getIndexName());
        options.setDimensions(e.getDimensions());
        options.setSimilarity(SimilarityFunction.cosine);
        log.info("初始化 ES 向量库 index=" + e.getIndexName() + " dimensions=" + e.getDimensions()
                + " provider=" + e.getProvider());
        return ElasticsearchVectorStore.builder(restClient, embeddingModel)
                .options(options)
                .initializeSchema(true)
                .build();
    }
}
