package com.ecommerce.service.impl;

import com.ecommerce.ai.event.ProductVectorEvent;
import com.ecommerce.dto.CreateProductDto;
import com.ecommerce.dto.StockItemDto;
import com.ecommerce.dto.UpdateProductDto;
import com.ecommerce.entity.Category;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductStock;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.mapper.CategoryMapper;
import com.ecommerce.mapper.ProductMapper;
import com.ecommerce.mapper.ProductStockMapper;
import com.ecommerce.service.IProductIndexService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductServiceImplTest {

    @Mock
    private ProductMapper productMapper;
    @Mock
    private ProductStockMapper stockMapper;
    @Mock
    private CategoryMapper categoryMapper;
    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private IProductIndexService productIndexService;
    @Mock
    private ElasticsearchOperations esOperations;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private ProductServiceImpl productService;

    @BeforeEach
    void setUp() {
        productService = new ProductServiceImpl(stockMapper, categoryMapper, redisTemplate,
                new ObjectMapper(), productIndexService, esOperations, eventPublisher);
        ReflectionTestUtils.setField(productService, "baseMapper", productMapper);
    }

    private StockItemDto sku(Long psid, String price) {
        StockItemDto sku = new StockItemDto();
        sku.setPsid(psid);
        sku.setStock(10);
        sku.setPrice(new BigDecimal(price));
        sku.setAttrs(Map.of("color", "black"));
        return sku;
    }

    private Category category() {
        Category category = new Category();
        category.setCid(2L);
        category.setCname("Phones");
        return category;
    }

    @Test
    void addRecalculatesLowestPriceFromSkus() {
        when(categoryMapper.selectById(2L)).thenReturn(category());
        when(productMapper.insert(any(Product.class))).thenAnswer(invocation -> {
            Product inserted = invocation.getArgument(0);
            inserted.setPid(100L);
            return 1;
        });
        when(stockMapper.insert(any(ProductStock.class))).thenReturn(1);
        CreateProductDto dto = new CreateProductDto();
        dto.setPname("Phone");
        dto.setCategoryId(2L);
        dto.setPrice(new BigDecimal("999.00"));
        dto.setSkus(List.of(sku(null, "12.50"), sku(null, "9.99")));

        productService.add(dto);

        verify(productMapper).insert(argThat((Product p) -> Long.valueOf(100L).equals(p.getPid())
                && p.getPrice().compareTo(new BigDecimal("9.99")) == 0
                && Integer.valueOf(1).equals(p.getStatus())
                && "Phones".equals(p.getCategoryName())));
        verify(stockMapper, times(2)).insert(any(ProductStock.class));
        verify(productIndexService).syncOne(100L);
        verify(eventPublisher).publishEvent(any(ProductVectorEvent.class));
    }

    @Test
    void updateRejectsSkuThatBelongsToAnotherProduct() {
        Product existing = new Product();
        existing.setPid(1L);
        when(productMapper.selectById(1L)).thenReturn(existing);
        when(categoryMapper.selectById(2L)).thenReturn(category());
        when(stockMapper.selectById(99L)).thenReturn(null);
        UpdateProductDto dto = new UpdateProductDto();
        dto.setPid(1L);
        dto.setCategoryId(2L);
        dto.setSkus(List.of(sku(99L, "10.00")));

        assertThrows(BusinessException.class, () -> productService.update(dto));

        verify(stockMapper).selectById(99L);
        verify(productIndexService, never()).syncOne(anyLong());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void updateStatusRejectsInvalidStatus() {
        assertThrows(BusinessException.class, () -> productService.updateStatus(1L, 9));

        verifyNoInteractions(productMapper, productIndexService, eventPublisher);
    }

    @Test
    void updateStatusRejectsMissingProduct() {
        when(productMapper.selectById(1L)).thenReturn(null);

        assertThrows(BusinessException.class, () -> productService.updateStatus(1L, 1));

        verify(productMapper, never()).updateById(any(Product.class));
        verifyNoInteractions(productIndexService, eventPublisher);
    }

    @Test
    void takingProductOfflineUpdatesRowAndPublishesRemoveEvent() {
        Product existing = new Product();
        existing.setPid(1L);
        existing.setStatus(1);
        when(productMapper.selectById(1L)).thenReturn(existing);
        when(productMapper.updateById(any(Product.class))).thenReturn(1);

        productService.updateStatus(1L, 2);

        verify(productMapper).updateById(argThat((Product p) -> Long.valueOf(1L).equals(p.getPid())
                && Integer.valueOf(2).equals(p.getStatus())));
        verify(productIndexService).syncOne(1L);
        ArgumentCaptor<ProductVectorEvent> captor = ArgumentCaptor.forClass(ProductVectorEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertTrue(captor.getValue().isDelete());
        assertNotNull(captor.getValue().getPid());
    }
}
