package com.ecommerce.config;

import com.alipay.api.AlipayClient;
import com.alipay.api.DefaultAlipayClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * 支付宝客户端装配
 *
 * <p>单例 AlipayClient 复用连接，避免每次支付请求都新建。
 * 启动时校验关键配置是否齐备：沙箱参数没配齐直接抛异常，避免上线后才发现支付全挂。</p>
 */
@Slf4j
@Configuration
@EnableConfigurationProperties(AlipayProperties.class)
public class AlipayConfig {

    @Bean
    public AlipayClient alipayClient(AlipayProperties props) {
        if (isBlank(props.getGateway()) || isBlank(props.getAppId())
                || isBlank(props.getPrivateKey()) || isBlank(props.getAlipayPublicKey())) {
            throw new IllegalStateException(
                    "支付宝配置不完整，请检查 ALIPAY_APP_ID / ALIPAY_PRIVATE_KEY / ALIPAY_PUBLIC_KEY 环境变量");
        }
        log.info("初始化支付宝客户端：gateway={}，appId={}，signType={}", props.getGateway(), props.getAppId(), props.getSignType());
        return new DefaultAlipayClient(
                props.getGateway(),
                props.getAppId(),
                props.getPrivateKey(),
                "json",
                props.getCharset(),
                props.getAlipayPublicKey(),
                props.getSignType());
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
