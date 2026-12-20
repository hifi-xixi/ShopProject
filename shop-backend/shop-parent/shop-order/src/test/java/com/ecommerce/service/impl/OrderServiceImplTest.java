package com.ecommerce.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.ecommerce.dto.CreateOrderDto;
import com.ecommerce.dto.CreateOrderItemDto;
import com.ecommerce.entity.Address;
import com.ecommerce.entity.Coupon;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderItem;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductStock;
import com.ecommerce.entity.UserCoupon;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.mapper.AddressMapper;
import com.ecommerce.mapper.CouponMapper;
import com.ecommerce.mapper.OrderItemMapper;
import com.ecommerce.mapper.OrderMapper;
import com.ecommerce.mapper.ProductMapper;
import com.ecommerce.mapper.ProductStockMapper;
import com.ecommerce.mapper.UserCouponMapper;
import com.ecommerce.mq.MqMessageSender;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.apache.ibatis.builder.MapperBuilderAssistant;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceImplTest {

    // MyBatis-Plus lambda wrappers need the entity's TableInfo cache in plain unit tests.
    static {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), UserCoupon.class);
    }

    @Mock
    private OrderMapper orderMapper;
    @Mock
    private OrderItemMapper orderItemMapper;
    @Mock
    private ProductMapper productMapper;
    @Mock
    private ProductStockMapper stockMapper;
    @Mock
    private AddressMapper addressMapper;
    @Mock
    private CouponMapper couponMapper;
    @Mock
    private UserCouponMapper userCouponMapper;
    @Mock
    private MqMessageSender mqSender;

    private OrderServiceImpl orderService;

    @BeforeEach
    void setUp() {
        orderService = new OrderServiceImpl(orderMapper, orderItemMapper, productMapper, stockMapper,
                addressMapper, couponMapper, userCouponMapper, mqSender, new ObjectMapper());
    }

    private CreateOrderDto orderDto(Long couponId) {
        CreateOrderItemDto item = new CreateOrderItemDto();
        item.setPsid(11L);
        item.setCnt(2);
        CreateOrderDto dto = new CreateOrderDto();
        dto.setItems(List.of(item));
        dto.setAddressId(31L);
        dto.setCouponId(couponId);
        return dto;
    }

    private ProductStock stock() {
        ProductStock stock = new ProductStock();
        stock.setPsid(11L);
        stock.setProductId(21L);
        stock.setPrice(new BigDecimal("100.00"));
        stock.setAttrs("{}");
        return stock;
    }

    private Product product() {
        Product product = new Product();
        product.setPid(21L);
        product.setPname("Phone");
        product.setImg("phone.png");
        return product;
    }

    private Address address(Long uid) {
        Address address = new Address();
        address.setId(31L);
        address.setUid(uid);
        address.setReceiver("Alice");
        address.setPhone("13800000000");
        address.setProvince("P");
        address.setCity("C");
        address.setDistrict("D");
        address.setDetail("Road 1");
        return address;
    }

    @Test
    void createOrderUsesServerSidePricesAndSendsMessages() {
        when(stockMapper.selectById(11L)).thenReturn(stock());
        when(productMapper.selectById(21L)).thenReturn(product());
        when(addressMapper.selectById(31L)).thenReturn(address(41L));
        when(orderMapper.insert(any(Order.class))).thenAnswer(invocation -> {
            Order inserted = invocation.getArgument(0);
            inserted.setId(51L);
            return 1;
        });

        Map<String, Object> result = orderService.createOrder(41L, orderDto(null));

        assertNotNull(result.get("orderNo"));
        assertEquals(0, new BigDecimal("200.00").compareTo((BigDecimal) result.get("totalAmount")));
        verify(orderMapper).insert(argThat((Order o) -> Long.valueOf(41L).equals(o.getUid())
                && Integer.valueOf(1).equals(o.getStatus())
                && o.getTotalAmount().compareTo(new BigDecimal("200.00")) == 0
                && "Alice".equals(o.getReceiverName())));
        verify(orderItemMapper).insert(argThat((OrderItem item) -> Long.valueOf(51L).equals(item.getOrderId())
                && Integer.valueOf(2).equals(item.getCnt())
                && item.getSubtotal().compareTo(new BigDecimal("200.00")) == 0));
        verify(mqSender, times(2)).send(anyString(), anyString(), eq("51"));
    }

    @Test
    void createOrderRejectsAddressOwnedByAnotherUser() {
        when(stockMapper.selectById(11L)).thenReturn(stock());
        when(productMapper.selectById(21L)).thenReturn(product());
        when(addressMapper.selectById(31L)).thenReturn(address(99L));

        assertThrows(BusinessException.class, () -> orderService.createOrder(41L, orderDto(null)));

        verify(orderMapper, never()).insert(any(Order.class));
        verifyNoInteractions(mqSender);
    }

    @Test
    void createOrderRejectsMissingStock() {
        when(stockMapper.selectById(11L)).thenReturn(null);

        assertThrows(BusinessException.class, () -> orderService.createOrder(41L, orderDto(null)));

        verify(orderMapper, never()).insert(any(Order.class));
        verifyNoInteractions(mqSender);
    }

    @Test
    void createOrderAppliesPercentageCouponDiscount() {
        UserCoupon userCoupon = new UserCoupon();
        userCoupon.setId(61L);
        userCoupon.setUid(41L);
        userCoupon.setCid(71L);
        userCoupon.setUseStatus(1);
        Coupon coupon = new Coupon();
        coupon.setCid(71L);
        coupon.setCouponType(3);
        coupon.setDiscountValue(new BigDecimal("90"));
        coupon.setStatus(1);

        when(stockMapper.selectById(11L)).thenReturn(stock());
        when(productMapper.selectById(21L)).thenReturn(product());
        when(addressMapper.selectById(31L)).thenReturn(address(41L));
        when(userCouponMapper.selectById(61L)).thenReturn(userCoupon);
        when(couponMapper.selectById(71L)).thenReturn(coupon);
        when(userCouponMapper.update(isNull(), any(com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper.class))).thenReturn(1);
        when(orderMapper.insert(any(Order.class))).thenAnswer(invocation -> {
            Order inserted = invocation.getArgument(0);
            inserted.setId(51L);
            return 1;
        });

        Map<String, Object> result = orderService.createOrder(41L, orderDto(61L));

        assertEquals(0, new BigDecimal("180.00").compareTo((BigDecimal) result.get("totalAmount")));
        verify(orderMapper).insert(argThat((Order o) -> o.getDiscountAmount().compareTo(new BigDecimal("20.00")) == 0
                && o.getTotalAmount().compareTo(new BigDecimal("180.00")) == 0));
        verify(userCouponMapper).update(isNull(), any(com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper.class));
        verify(mqSender, times(2)).send(anyString(), anyString(), eq("51"));
    }

    @Test
    void createOrderRejectsCouponOwnedByAnotherUser() {
        UserCoupon userCoupon = new UserCoupon();
        userCoupon.setId(61L);
        userCoupon.setUid(99L);
        userCoupon.setCid(71L);
        userCoupon.setUseStatus(1);
        when(stockMapper.selectById(11L)).thenReturn(stock());
        when(productMapper.selectById(21L)).thenReturn(product());
        when(addressMapper.selectById(31L)).thenReturn(address(41L));
        when(userCouponMapper.selectById(61L)).thenReturn(userCoupon);

        assertThrows(BusinessException.class, () -> orderService.createOrder(41L, orderDto(61L)));

        verify(orderMapper, never()).insert(any(Order.class));
        verifyNoInteractions(mqSender);
    }

    @Test
    void createOrderRejectsCouponAlreadyClaimedByConcurrentOrder() {
        UserCoupon userCoupon = new UserCoupon();
        userCoupon.setId(61L);
        userCoupon.setUid(41L);
        userCoupon.setCid(71L);
        userCoupon.setUseStatus(1);
        Coupon coupon = new Coupon();
        coupon.setCid(71L);
        coupon.setCouponType(3);
        coupon.setDiscountValue(new BigDecimal("90"));
        coupon.setStatus(1);

        when(stockMapper.selectById(11L)).thenReturn(stock());
        when(productMapper.selectById(21L)).thenReturn(product());
        when(addressMapper.selectById(31L)).thenReturn(address(41L));
        when(userCouponMapper.selectById(61L)).thenReturn(userCoupon);
        when(couponMapper.selectById(71L)).thenReturn(coupon);
        when(userCouponMapper.update(isNull(), any(com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper.class)))
                .thenReturn(0);

        assertThrows(BusinessException.class, () -> orderService.createOrder(41L, orderDto(61L)));

        verify(orderMapper, never()).insert(any(Order.class));
        verifyNoInteractions(mqSender);
    }
}
