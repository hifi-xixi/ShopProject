package com.ecommerce.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.ecommerce.entity.Car;
import com.ecommerce.entity.ProductStock;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.mapper.CarMapper;
import com.ecommerce.mapper.ProductMapper;
import com.ecommerce.mapper.ProductStockMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 购物车服务单元测试（Redis 操作用 Mockito 模拟，不依赖本地 Redis）。
 */
@ExtendWith(MockitoExtension.class)
class CarServiceImplTest {

    static {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Car.class);
    }

    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private HashOperations<String, Object, Object> hashOps;
    @Mock
    private CarMapper carMapper;
    @Mock
    private ProductStockMapper stockMapper;
    @Mock
    private ProductMapper productMapper;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private CarServiceImpl carService;

    @BeforeEach
    void setUp() {
        carService = new CarServiceImpl(redisTemplate, carMapper, stockMapper, productMapper, objectMapper);
    }

    @Test
    void addRejectsMissingStock() {
        when(stockMapper.selectById(2L)).thenReturn(null);

        assertThrows(BusinessException.class, () -> carService.add(1L, 2L, 1));
    }

    @Test
    void addRejectsEmptyStock() {
        ProductStock stock = new ProductStock();
        stock.setPsid(2L);
        stock.setStock(0);
        when(stockMapper.selectById(2L)).thenReturn(stock);

        assertThrows(BusinessException.class, () -> carService.add(1L, 2L, 1));
    }

    @Test
    void addCapsQuantityAtAvailableStock() throws Exception {
        ProductStock stock = new ProductStock();
        stock.setPsid(1L);
        stock.setStock(5);
        when(stockMapper.selectById(1L)).thenReturn(stock);
        when(redisTemplate.opsForHash()).thenReturn(hashOps);
        when(hashOps.get("car:1", "1")).thenReturn("{\"psid\":1,\"cnt\":4,\"selected\":1}");

        carService.add(1L, 1L, 3);

        ArgumentCaptor<Object> value = ArgumentCaptor.forClass(Object.class);
        verify(hashOps).put(eq("car:1"), eq("1"), value.capture());
        JsonNode json = objectMapper.readTree(value.getValue().toString());
        assertEquals(5, json.get("cnt").asInt());
        assertEquals(1, json.get("selected").asInt());
    }

    @Test
    void listFallsBackToDatabaseWhenRedisIsEmpty() {
        when(redisTemplate.opsForHash()).thenReturn(hashOps);
        when(hashOps.entries("car:1")).thenReturn(Map.of());
        when(carMapper.selectList(any())).thenReturn(java.util.List.of());

        assertTrue(carService.list(1L).isEmpty());
        verify(carMapper).selectList(any());
    }
}
