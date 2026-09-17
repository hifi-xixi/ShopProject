package com.ecommerce.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 智能客服对话入参
 */
@Data
public class AiChatDto {

    /** 用户这次问的话 */
    @NotBlank(message = "请先输入您的问题")
    @Size(max = 500, message = "问题太长了，请精简到 500 字以内")
    private String message;

    /**
     * 会话 id：前端生成（如 uuid）并存在 localStorage，同一次咨询沿用同一个 id。
     * 不传时后端会按「用户id + 当天」兜底生成，保证同一个用户当天连续提问仍在同一会话里。
     */
    private String conversationId;
}
