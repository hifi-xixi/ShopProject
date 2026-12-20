package com.ecommerce.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ecommerce.exception.GlobalExceptionHandler;
import com.ecommerce.service.IProductIndexService;
import com.ecommerce.service.IProductService;
import com.ecommerce.vo.ProductSearchVo;
import com.ecommerce.vo.ProductVo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 商品查询接口的 MockMvc 测试：分页参数透传、搜索排序参数、参数异常统一处理。
 */
@ExtendWith(MockitoExtension.class)
class ProductControllerTest {

    @Mock
    private IProductService productService;
    @Mock
    private IProductIndexService productIndexService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new ProductController(productService, productIndexService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void pageDelegatesPaginationAndCategory() throws Exception {
        ProductVo vo = new ProductVo();
        vo.setPid(1L);
        vo.setPname("Phone");
        Page<ProductVo> page = new Page<>(1, 2, 1);
        page.setRecords(List.of(vo));
        when(productService.page(1, 2, 5L, null)).thenReturn(page);

        mockMvc.perform(get("/shop/product/page")
                        .param("page", "1")
                        .param("size", "2")
                        .param("categoryId", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.records[0].pname").value("Phone"));

        verify(productService).page(1, 2, 5L, null);
    }

    @Test
    void searchDelegatesKeywordPageSizeAndSort() throws Exception {
        ProductSearchVo vo = new ProductSearchVo();
        vo.setPname("Phone");
        Page<ProductSearchVo> page = new Page<>(2, 3, 0);
        page.setRecords(List.of(vo));
        when(productService.search(2, 3, null, "phone", "salesDesc")).thenReturn(page);

        mockMvc.perform(get("/shop/product/search")
                        .param("keyword", "phone")
                        .param("page", "2")
                        .param("size", "3")
                        .param("sort", "salesDesc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.records[0].pname").value("Phone"));

        verify(productService).search(2, 3, null, "phone", "salesDesc");
    }

    @Test
    void invalidPaginationTypeReturnsUnified400() throws Exception {
        mockMvc.perform(get("/shop/product/page").param("page", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }
}
