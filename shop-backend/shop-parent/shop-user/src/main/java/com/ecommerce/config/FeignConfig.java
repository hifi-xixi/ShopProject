package com.ecommerce.config;

import feign.RequestInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Feign 全局配置
 *
 * <p>给所有 Feign 请求自动带上内部服务凭证头 X-Internal-Token，
 * 优惠券服务靠它区分"真正的服务间调用"和"外部用户伪造请求"。</p>
 */
@Configuration
public class FeignConfig {

    @Bean
    public RequestInterceptor internalTokenInterceptor(@Value("${service.internal-token}") String token) {
        return template -> template.header("X-Internal-Token", token);
    }
}
