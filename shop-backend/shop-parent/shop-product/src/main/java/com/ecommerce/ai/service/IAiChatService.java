package com.ecommerce.ai.service;

import com.ecommerce.ai.dto.AiChatDto;
import com.ecommerce.ai.vo.AiChatReplyVo;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 智能客服
 *
 * <p>客服在回答前会自动检索商品库、并按需调用工具查真实数据，
 * 因此可以回答「这个鞋多少钱」「还有货吗」「我的订单到哪了」这类具体问题。</p>
 */
public interface IAiChatService {

    /**
     * 同步问答：一次性返回完整回答
     *
     * @param uid 当前登录用户 id（由网关注入的请求头得到，非前端可控）
     */
    AiChatReplyVo chat(Long uid, AiChatDto dto);

    /**
     * 流式问答（SSE）：回答逐字推送，体验更好
     *
     * <p>注意：本方法在返回 emitter 之前就会完成参数校验并可能抛业务异常，
     * 这样校验失败时前端收到的是正常的 JSON 错误响应，而不是一个断掉的 SSE 流。</p>
     */
    SseEmitter chatStream(Long uid, AiChatDto dto);
}
