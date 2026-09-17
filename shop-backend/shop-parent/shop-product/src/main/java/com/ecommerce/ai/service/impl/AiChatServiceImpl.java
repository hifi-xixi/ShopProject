package com.ecommerce.ai.service.impl;

import cn.hutool.core.date.DateUtil;
import com.ecommerce.ai.config.AiProperties;
import com.ecommerce.ai.dto.AiChatDto;
import com.ecommerce.ai.feign.IOrderFeignClient;
import com.ecommerce.ai.service.IAiChatService;
import com.ecommerce.ai.service.IAiProductService;
import com.ecommerce.ai.tool.OrderAiTools;
import com.ecommerce.ai.tool.ProductAiTools;
import com.ecommerce.ai.vo.AiChatReplyVo;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.vo.ProductVo;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.regex.Pattern;

/**
 * 智能客服实现
 *
 * <p>一次问答的完整链路：</p>
 * <ol>
 *   <li>用顾客问题在商品向量库做语义召回，把命中的商品作为参考资料拼进提示词（轻量 RAG）；</li>
 *   <li>把 DeepSeek 的系统提示词 + 会话历史（Redis）+ 参考资料一起交给模型；</li>
 *   <li>模型按需调用工具查真实价格/库存/订单，最终生成回答；</li>
 *   <li>回答与问题写回 Redis 会话记忆，供后续轮次使用。</li>
 * </ol>
 *
 * <p><b>降级设计</b>：向量库不可用时（模型没下载、ES 挂了、索引为空），
 * 只跳过第 1 步，客服仍能靠工具查商品和订单正常回答——RAG 是增强而不是前提。</p>
 */
@Slf4j
@Service
public class AiChatServiceImpl implements IAiChatService {

    /** SSE 连接超时（毫秒）：模型带工具调用时耗时较长，给足 3 分钟 */
    private static final long SSE_TIMEOUT_MS = 180_000L;

    /** 会话 id 白名单字符，避免奇怪字符污染 Redis key */
    private static final Pattern CONVERSATION_ID_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{1,64}$");

    /** DeepSeek 未配置时 yml 里的占位值 */
    private static final String PLACEHOLDER_KEY = "not-configured";

    private final ChatClient customerServiceChatClient;
    private final IAiProductService aiProductService;
    private final ProductAiTools productAiTools;
    private final IOrderFeignClient orderFeignClient;
    private final ObjectMapper objectMapper;
    private final AiProperties aiProperties;
    private final ThreadPoolTaskExecutor aiChatExecutor;
    private final String deepseekApiKey;

    public AiChatServiceImpl(@Qualifier("customerServiceChatClient") ChatClient customerServiceChatClient,
                             IAiProductService aiProductService,
                             ProductAiTools productAiTools,
                             IOrderFeignClient orderFeignClient,
                             ObjectMapper objectMapper,
                             AiProperties aiProperties,
                             @Qualifier("aiChatExecutor") ThreadPoolTaskExecutor aiChatExecutor,
                             @Value("${spring.ai.deepseek.api-key:}") String deepseekApiKey) {
        this.customerServiceChatClient = customerServiceChatClient;
        this.aiProductService = aiProductService;
        this.productAiTools = productAiTools;
        this.orderFeignClient = orderFeignClient;
        this.objectMapper = objectMapper;
        this.aiProperties = aiProperties;
        this.aiChatExecutor = aiChatExecutor;
        this.deepseekApiKey = deepseekApiKey;
    }

    // ==================== 同步问答 ====================

    @Override
    public AiChatReplyVo chat(Long uid, AiChatDto dto) {
        ensureAvailable(uid, dto);
        String conversationId = resolveConversationId(uid, dto.getConversationId());
        String systemText = buildSystemText(retrieveReferences(dto.getMessage()));

        String reply;
        try {
            reply = customerServiceChatClient.prompt()
                    .system(systemText)
                    .user(dto.getMessage())
                    .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, memoryKey(uid, conversationId)))
                    .tools(productAiTools, orderTools(uid))
                    .call()
                    .content();
        } catch (Exception e) {
            log.error("智能客服回答失败 uid=" + uid + " conversationId=" + conversationId, e);
            throw new BusinessException("客服暂时不可用，请稍后再试（" + brief(e) + "）");
        }
        if (!StringUtils.hasText(reply)) {
            reply = "抱歉，我这边没有理解您的问题，能再具体说明一下吗？";
        }
        return new AiChatReplyVo(reply, conversationId);
    }

    // ==================== 流式问答（SSE） ====================

    @Override
    public SseEmitter chatStream(Long uid, AiChatDto dto) {
        // 校验全部前置：抛 BusinessException 时还没创建 emitter，走 GlobalExceptionHandler。
        // 注意本接口映射带 produces=text/event-stream，异常响应会被内容协商挡成 406（无 body），
        // 所以前端拿到 406 后会退回一次性接口 /ai/chat 取值 —— 错误提示最终由那条路径给出。
        ensureAvailable(uid, dto);
        String conversationId = resolveConversationId(uid, dto.getConversationId());
        String systemText = buildSystemText(retrieveReferences(dto.getMessage()));

        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        // 持有订阅，客户端断开时及时取消，避免白跑一次模型调用
        Disposable[] subscription = new Disposable[1];
        emitter.onCompletion(() -> cancel(subscription));
        emitter.onTimeout(() -> {
            cancel(subscription);
            emitter.complete();
        });
        emitter.onError(e -> cancel(subscription));

        aiChatExecutor.execute(() -> {
            try {
                Flux<String> flux = customerServiceChatClient.prompt()
                        .system(systemText)
                        .user(dto.getMessage())
                        .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, memoryKey(uid, conversationId)))
                        .tools(productAiTools, orderTools(uid))
                        .stream()
                        .content();

                subscription[0] = flux.subscribe(
                        token -> sendToken(emitter, token),
                        error -> {
                            log.error("智能客服流式回答失败 uid=" + uid + " conversationId=" + conversationId, error);
                            sendEvent(emitter, "error", "客服暂时不可用：" + brief(error));
                            emitter.complete();
                        },
                        emitter::complete);
            } catch (Exception e) {
                log.error("智能客服流式回答启动失败 uid=" + uid, e);
                sendEvent(emitter, "error", "客服暂时不可用：" + brief(e));
                emitter.complete();
            }
        });

        // 首帧先把会话 id 告诉前端，便于前端持久化后继续多轮对话
        sendEvent(emitter, "conversationId", conversationId);
        return emitter;
    }

    // ==================== 提示词组装 ====================

    /**
     * RAG 召回：失败只记日志、返回空列表，绝不影响对话本身
     */
    private List<ProductVo> retrieveReferences(String question) {
        int topK = aiProperties.getChat().getRagTopK();
        if (topK <= 0) {
            return List.of();
        }
        try {
            return aiProductService.semanticSearch(question, topK);
        } catch (Exception e) {
            log.warn("客服 RAG 召回失败，本轮回答跳过商品参考资料：{}", e.getMessage());
            return List.of();
        }
    }

    /**
     * 系统提示词 = 基础提示词 + 本轮 RAG 参考资料
     *
     * <p><b>参考资料必须放系统消息，不能拼进用户消息。</b>
     * {@code MessageChatMemoryAdvisor} 会把「用户消息」原样写进会话历史，
     * 如果把商品清单拼在用户消息里，每轮都会有一份召回结果永久留在上下文中：
     * token 持续膨胀，而且几轮之前的旧召回还会继续参与后续推理、误导模型。
     * 放系统消息则每轮现算现用，天然不进历史。</p>
     *
     * <p>另外这里明确写了「不得据此编造」：向量召回是相似度匹配，可能召回不相关的商品，
     * 不约束的话模型容易把无关商品的信息强行套到顾客问题上。</p>
     */
    private String buildSystemText(List<ProductVo> references) {
        String base = aiProperties.getChat().getSystemPrompt();
        if (references == null || references.isEmpty()) {
            return base == null ? "" : base;
        }
        StringBuilder sb = new StringBuilder(base == null ? "" : base);
        sb.append("\n\n【系统检索到的可能相关商品，仅供参考；若与顾客问题无关请直接忽略，不得据此编造信息】\n");
        for (ProductVo p : references) {
            sb.append("- ").append(p.getPname());
            if (p.getPrice() != null) {
                sb.append("，底价 ").append(p.getPrice()).append(" 元");
            }
            if (StringUtils.hasText(p.getBrandName())) {
                sb.append("，品牌 ").append(p.getBrandName());
            }
            if (StringUtils.hasText(p.getCategoryName())) {
                sb.append("，类目 ").append(p.getCategoryName());
            }
            sb.append("（商品id=").append(p.getPid()).append("）\n");
        }
        return sb.toString();
    }

    /**
     * 订单工具按请求新建，把 uid 绑死在实例里
     *
     * <p>这是刻意的安全设计：uid 不经过模型，模型无法通过构造工具参数去查别人的订单。</p>
     */
    private OrderAiTools orderTools(Long uid) {
        return new OrderAiTools(orderFeignClient, uid, objectMapper);
    }

    // ==================== 校验与工具方法 ====================

    private void ensureAvailable(Long uid, AiChatDto dto) {
        if (!aiProperties.isEnabled()) {
            throw new BusinessException("AI 功能未开启（shop.ai.enabled=false）");
        }
        if (uid == null) {
            throw new BusinessException("请先登录后再使用智能客服");
        }
        if (dto == null || !StringUtils.hasText(dto.getMessage())) {
            throw new BusinessException("请先输入您的问题");
        }
        if (!StringUtils.hasText(deepseekApiKey) || PLACEHOLDER_KEY.equals(deepseekApiKey)) {
            throw new BusinessException("智能客服未配置，请设置环境变量 DEEPSEEK_API_KEY 后重试");
        }
    }

    /**
     * 会话 id：前端传了且格式合法就用它；否则按「用户 + 日期」兜底，
     * 保证同一个用户当天不传 id 也能延续上下文。做白名单校验是为了防止
     * 任意字符串被拼进 Redis key（key 注入 / 超长 key）。
     */
    private String resolveConversationId(Long uid, String fromClient) {
        if (StringUtils.hasText(fromClient) && CONVERSATION_ID_PATTERN.matcher(fromClient).matches()) {
            return fromClient;
        }
        return "u" + uid + "-" + DateUtil.today();
    }

    /**
     * 会话记忆的真实 key：{@code uid + ":" + 客户端会话id}
     *
     * <p><b>必须加上 uid 前缀</b>。客户端传上来的 conversationId 是它自己可控的字符串，
     * 而兜底 id（{@code u3-2026-09-17}）恰好也能通过白名单校验；如果直接用客户端给的值当 Redis key，
     * 攻击者只要枚举 {@code u1-今天} / {@code u2-今天} 就能读到、甚至往别人的会话里注入内容
     * （用户 id 是自增小整数、日期是公开信息，枚举成本极低）。</p>
     *
     * <p>加上服务端从网关注入的 uid 前缀后，客户端无论在 id 里写什么都不可能越出自己的命名空间——
     * 白名单正则不允许 {@code :}，所以也没法伪造前缀。</p>
     */
    private String memoryKey(Long uid, String conversationId) {
        return uid + ":" + conversationId;
    }

    private void sendToken(SseEmitter emitter, String token) {
        if (token == null || token.isEmpty()) {
            return;
        }
        sendEvent(emitter, "message", token);
    }

    private void sendEvent(SseEmitter emitter, String name, String data) {
        try {
            emitter.send(SseEmitter.event().name(name).data(data));
        } catch (Exception e) {
            // 客户端可能已断开，这里静默即可，不需打扰业务
            log.debug("SSE 推送失败（客户端可能已断开）：{}", e.getMessage());
        }
    }

    private void cancel(Disposable[] subscription) {
        if (subscription[0] != null && !subscription[0].isDisposed()) {
            subscription[0].dispose();
        }
    }

    private String brief(Throwable e) {
        String msg = e.getMessage();
        if (msg == null || msg.isBlank()) {
            return e.getClass().getSimpleName();
        }
        return msg.length() > 150 ? msg.substring(0, 150) + "..." : msg;
    }
}
