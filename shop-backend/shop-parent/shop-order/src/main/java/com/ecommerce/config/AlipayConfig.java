package com.ecommerce.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 支付宝客户端装配
 *
 * <p>支付宝是可选能力：缺少沙箱/正式凭据时不会阻塞订单服务启动，
 * 支付相关接口会返回明确错误。凭据齐全时，客户端在首次支付调用时惰性初始化。</p>
 */
@Slf4j
@Configuration
@EnableConfigurationProperties(AlipayProperties.class)
public class AlipayConfig {

    public AlipayConfig(AlipayProperties props) {
        if (props.isConfigured()) {
            log.info("支付宝配置已就绪，支付客户端将在首次使用时初始化");
        } else {
            log.warn("支付宝配置不完整，支付相关接口将返回错误；请设置 "
                    + "ALIPAY_APP_ID / ALIPAY_PRIVATE_KEY / ALIPAY_PUBLIC_KEY 环境变量");
        }
    }
}
