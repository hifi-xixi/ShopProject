package com.ecommerce.ai.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 智能客服应答
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AiChatReplyVo {

    /** 客服回答内容 */
    private String reply;

    /** 会话 id：前端拿到后要存下来，后续提问带上它才能延续上下文 */
    private String conversationId;
}
