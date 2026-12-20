package com.ecommerce.controller;

import com.ecommerce.dto.CreateOrderDto;
import com.ecommerce.exception.GlobalExceptionHandler;
import com.ecommerce.service.IOrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 订单接口 MockMvc 测试：缺少登录头、参数类型错误、请求体校验失败、成功下单返回。
 */
@ExtendWith(MockitoExtension.class)
class OrderControllerTest {

    @Mock
    private IOrderService orderService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders
                .standaloneSetup(new OrderController(orderService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void listWithoutUserHeaderReturnsUnified400() throws Exception {
        mockMvc.perform(get("/shop/order/list"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("未登录或登录已过期"));
    }

    @Test
    void listWithBadPageTypeReturnsUnified400() throws Exception {
        mockMvc.perform(get("/shop/order/list")
                        .header("userId", "1")
                        .param("page", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void createWithMissingItemsReturnsValidationMessage() throws Exception {
        mockMvc.perform(post("/shop/order/create")
                        .header("userId", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":31}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("订单至少需要一个商品"));
    }

    @Test
    void createWithMalformedJsonReturnsUnified400() throws Exception {
        mockMvc.perform(post("/shop/order/create")
                        .header("userId", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{bad json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("请求体格式不正确"));
    }

    @Test
    void createReturnsOrderNumber() throws Exception {
        when(orderService.createOrder(eq(1L), any(CreateOrderDto.class)))
                .thenReturn(Map.of("orderNo", "ORDER-1"));
        String body = "{\"items\":[{\"psid\":1,\"cnt\":1}],\"addressId\":31}";

        mockMvc.perform(post("/shop/order/create")
                        .header("userId", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.orderNo").value("ORDER-1"));

        verify(orderService).createOrder(eq(1L), any(CreateOrderDto.class));
    }
}
