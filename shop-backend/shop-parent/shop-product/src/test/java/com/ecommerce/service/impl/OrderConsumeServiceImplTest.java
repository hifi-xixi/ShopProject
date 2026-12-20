package com.ecommerce.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderItem;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.mapper.OrderItemMapper;
import com.ecommerce.mapper.OrderMapper;
import com.ecommerce.mapper.ProductStockMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 库存扣减/回补消费者单元测试。
 */
@ExtendWith(MockitoExtension.class)
class OrderConsumeServiceImplTest {

    static {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Order.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), OrderItem.class);
    }

    @Mock
    private OrderMapper orderMapper;
    @Mock
    private OrderItemMapper orderItemMapper;
    @Mock
    private ProductStockMapper stockMapper;

    private OrderConsumeServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new OrderConsumeServiceImpl(orderMapper, orderItemMapper, stockMapper);
    }

    private Order order(int status) {
        Order order = new Order();
        order.setId(1L);
        order.setStatus(status);
        order.setPayStatus(0);
        return order;
    }

    private OrderItem item(long psid, int cnt) {
        OrderItem item = new OrderItem();
        item.setOrderId(1L);
        item.setPsid(psid);
        item.setCnt(cnt);
        item.setProductName("Phone");
        return item;
    }

    @Test
    void deductAndConfirmDeductsStockAndConfirmsOrder() {
        when(orderMapper.selectById(1L)).thenReturn(order(1));
        when(orderItemMapper.selectList(any())).thenReturn(List.of(item(11L, 2)));
        when(stockMapper.decStock(11L, 2)).thenReturn(1);

        service.deductAndConfirm(1L);

        verify(stockMapper).decStock(11L, 2);
        verify(orderMapper).update(isNull(), any());
    }

    @Test
    void deductAndConfirmSkipsAlreadyProcessedOrder() {
        when(orderMapper.selectById(1L)).thenReturn(order(2));

        service.deductAndConfirm(1L);

        verifyNoInteractions(orderItemMapper, stockMapper);
        verify(orderMapper, never()).update(isNull(), any());
    }

    @Test
    void deductAndConfirmFailsWhenStockIsInsufficient() {
        when(orderMapper.selectById(1L)).thenReturn(order(1));
        when(orderItemMapper.selectList(any())).thenReturn(List.of(item(11L, 2)));
        when(stockMapper.decStock(11L, 2)).thenReturn(0);

        assertThrows(BusinessException.class, () -> service.deductAndConfirm(1L));

        verify(orderMapper, never()).update(isNull(), any());
    }

    @Test
    void restockSkipsWhenOrderAlreadyRestocked() {
        when(orderMapper.update(isNull(), any())).thenReturn(0);

        service.restock(1L);

        verifyNoInteractions(orderItemMapper, stockMapper);
    }

    @Test
    void restockIncrementsStockAfterAtomicGuard() {
        when(orderMapper.update(isNull(), any())).thenReturn(1);
        when(orderItemMapper.selectList(any())).thenReturn(List.of(item(11L, 2)));

        service.restock(1L);

        verify(stockMapper).incStock(11L, 2);
    }
}
