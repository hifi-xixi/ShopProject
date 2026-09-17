package com.ecommerce.ai.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 「图片生成商品详情」入参
 */
@Data
public class AiImageDraftDto {

    /** 商品图片：七牛 key 或完整 URL 都可以 */
    @NotBlank(message = "请先上传商品图片")
    private String img;
}
