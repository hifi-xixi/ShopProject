package com.ecommerce.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.ecommerce.config.AlipayProperties;
import com.ecommerce.entity.Order;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.mapper.OrderMapper;
import com.ecommerce.service.IOrderService;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 支付宝为可选能力：缺少凭据时服务可启动、支付接口返回明确业务错误。
 */
@ExtendWith(MockitoExtension.class)
class PayServiceImplTest {

    static {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Order.class);
    }

    @Mock
    private OrderMapper orderMapper;
    @Mock
    private IOrderService orderService;

    private PayServiceImpl serviceWithoutAlipay() {
        return new PayServiceImpl(new AlipayProperties(), orderMapper, orderService);
    }

    @Test
    void prepayWithoutAlipayConfigReturnsClearBusinessError() {
        Order order = new Order();
        order.setId(1L);
        order.setUid(1L);
        order.setOrderNo("ORDER-1");
        order.setPayStatus(0);
        order.setStatus(2);
        order.setTotalAmount(new BigDecimal("10.00"));
        when(orderMapper.selectOne(any())).thenReturn(order);

        BusinessException error = assertThrows(BusinessException.class,
                () -> serviceWithoutAlipay().prepay(1L, "ORDER-1"));

        assertTrue(error.getMessage().contains("支付宝支付未配置"));
    }

    @Test
    void notifyWithoutAlipayConfigReturnsFailure() {
        assertEquals("failure", serviceWithoutAlipay().handleNotify(Map.of("out_trade_no", "ORDER-1")));
    }
}
