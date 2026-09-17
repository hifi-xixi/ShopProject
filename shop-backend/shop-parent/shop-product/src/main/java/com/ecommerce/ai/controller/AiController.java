package com.ecommerce.ai.controller;

import com.ecommerce.ai.dto.AiChatDto;
import com.ecommerce.ai.dto.AiImageDraftDto;
import com.ecommerce.ai.service.IAiChatService;
import com.ecommerce.ai.service.IAiProductService;
import com.ecommerce.ai.vo.AiChatReplyVo;
import com.ecommerce.ai.vo.AiProductDraftVo;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.util.R;
import com.ecommerce.vo.ProductVo;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

/**
 * AI 能力接口
 *
 * <pre>
 * 公开：GET  /shop/product/ai/recommend/{pid}  相似商品推荐（商品详情页「猜你喜欢」）
 * 需登录：POST /shop/product/ai/generate-draft 图片生成商品详情草稿
 * 需登录：POST /shop/product/ai/chat            智能客服（一次性返回）
 * 需登录：POST /shop/product/ai/chat/stream     智能客服（SSE 流式返回）
 * 需登录：POST /shop/product/ai/reindex         全量重建商品向量库
 * </pre>
 *
 * <p>除推荐外都要求登录：客服要按登录用户隔离订单数据；
 * 图片生成和重建向量库都会消耗外部模型额度，不应该让匿名用户随意触发。
 * 网关白名单见 {@code AuthGlobalFilter}。</p>
 */
@RestController
@RequestMapping("/shop/product/ai")
public class AiController {

    private final IAiProductService aiProductService;
    private final IAiChatService aiChatService;

    public AiController(IAiProductService aiProductService, IAiChatService aiChatService) {
        this.aiProductService = aiProductService;
        this.aiChatService = aiChatService;
    }

    /**
     * 相似商品推荐：以当前商品为语义基准召回相似商品，排除自己
     */
    @GetMapping("/recommend/{pid}")
    public R<List<ProductVo>> recommend(@PathVariable Long pid,
                                        @RequestParam(required = false) Integer size) {
        return R.success(aiProductService.recommend(pid, size));
    }

    /**
     * 根据商品图片生成商品详情草稿（返回给商家确认后再提交，不会直接落库）
     */
    @PostMapping("/generate-draft")
    public R<AiProductDraftVo> generateDraft(@Valid @RequestBody AiImageDraftDto dto) {
        return R.success(aiProductService.generateDraftFromImage(dto.getImg()));
    }

    /**
     * 智能客服（同步）：一次性返回完整回答
     */
    @PostMapping("/chat")
    public R<AiChatReplyVo> chat(@RequestHeader(value = "userId", required = false) Long uid,
                                 @Valid @RequestBody AiChatDto dto) {
        return R.success(aiChatService.chat(currentUid(uid), dto));
    }

    /**
     * 智能客服（流式）：SSE 逐字推送
     *
     * <p>前端用 fetch 读取流（EventSource 无法自定义 Authorization 头，所以不能用它）。
     * 事件名约定：{@code conversationId} = 会话 id，{@code message} = 回答片段，{@code error} = 出错提示。</p>
     *
     * <p>{@code produces} 不能去掉：SseEmitter 响应体的 {@code text/event-stream} 内容类型
     * 就是靠它设的（Spring 的 ResponseBodyEmitterReturnValueHandler 不会自己设）。
     * 副作用是——校验失败等异常走 GlobalExceptionHandler 时，可写类型只剩 event-stream，
     * 会被内容协商挡成 <b>406 且无响应体</b>。前端因此拿不到具体错误文案，
     * 需要靠退回一次性接口 /ai/chat 才能把真正的原因（如「未配置 DEEPSEEK_API_KEY」）显示出来。</p>
     */
    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter chatStream(@RequestHeader(value = "userId", required = false) Long uid,
                                 @Valid @RequestBody AiChatDto dto) {
        return aiChatService.chatStream(currentUid(uid), dto);
    }

    /**
     * 全量重建商品向量库（存量商品回填 / 索引损坏后修复）
     */
    @PostMapping("/reindex")
    public R<Integer> reindex(@RequestHeader(value = "userId", required = false) Long uid) {
        currentUid(uid);
        return R.success(aiProductService.reindexAll());
    }

    /**
     * 与订单服务的 Controller 保持一致的取当前用户写法：
     * uid 来自网关注入的请求头（客户端伪造的会被网关剥掉），拿不到就是未登录
     */
    private Long currentUid(Long uid) {
        if (uid == null) {
            throw new BusinessException("未登录或登录已过期");
        }
        return uid;
    }
}
