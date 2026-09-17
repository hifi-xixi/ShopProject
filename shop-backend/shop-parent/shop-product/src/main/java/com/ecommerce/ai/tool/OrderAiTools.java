package com.ecommerce.ai.tool;

import cn.hutool.core.date.DateUtil;
import com.ecommerce.ai.feign.IOrderFeignClient;
import com.ecommerce.ai.vo.AiOrderItemVo;
import com.ecommerce.ai.vo.AiOrderPageVo;
import com.ecommerce.ai.vo.AiOrderVo;
import com.ecommerce.util.R;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 智能客服的「订单类」工具
 *
 * <p><b>这个类刻意做成「每次对话新建一个实例」而不是单例 Bean</b>，
 * 因为 {@code uid} 是构造时绑定的：每个请求 `new OrderAiTools(feign, uid, mapper)`。
 * 这样模型无论怎么诱导、无论工具参数怎么填，都只能查到<b>当前登录顾客自己</b>的订单——
 * user_id 不在模型可控制的参数里，从结构上杜绝了越权查询他人订单。</p>
 */
@Slf4j
public class OrderAiTools {

    /** 单次最多返回几条订单，避免上下文过长 */
    private static final int MAX_ORDERS = 5;

    /** 每笔订单最多展示几个商品项 */
    private static final int MAX_ITEMS = 5;

    private final IOrderFeignClient orderFeignClient;
    private final Long uid;
    private final ObjectMapper objectMapper;

    public OrderAiTools(IOrderFeignClient orderFeignClient, Long uid, ObjectMapper objectMapper) {
        this.orderFeignClient = orderFeignClient;
        this.uid = uid;
        this.objectMapper = objectMapper;
    }

    @Tool(name = "listMyOrders",
            description = "查询当前登录顾客自己的订单列表。顾客问「我的订单」「我买了什么」"
                    + "「订单到哪了」「有没有没付款的订单」时用这个工具。只能查到该顾客本人的订单。")
    public String listMyOrders(
            @ToolParam(description = "支付状态过滤：0=未支付 1=支付中 2=已支付 3=已关闭；不传表示查全部", required = false)
            Integer payStatus) {

        try {
            R<AiOrderPageVo> resp = orderFeignClient.list(uid, 1, MAX_ORDERS, payStatus);
            if (resp == null || resp.getCode() != 200 || resp.getData() == null) {
                return json(Map.of("error", resp == null ? "订单服务无响应" : resp.getMsg()));
            }

            List<Map<String, Object>> orders = new ArrayList<>();
            List<AiOrderVo> records = resp.getData().getRecords();
            if (records != null) {
                for (AiOrderVo o : records) {
                    orders.add(toOrderMap(o));
                }
            }

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("total", resp.getData().getTotal());
            result.put("orders", orders);
            if (orders.isEmpty()) {
                result.put("hint", "该顾客没有符合条件的订单，请如实告知，不要编造订单信息");
            }
            return json(result);
        } catch (Exception e) {
            // 订单服务不可用是常见故障，这里兜成一句可读提示，不能让整轮客服对话失败
            log.error("客服工具 listMyOrders 执行失败 uid=" + uid, e);
            return json(Map.of("error", "订单服务暂时不可用，请引导顾客稍后再试或联系人工客服"));
        }
    }

    @Tool(name = "getMyOrderDetail",
            description = "按订单号查询当前登录顾客某笔订单的详情，包含收货信息、金额和商品明细。"
                    + "顾客给出具体订单号、或问某笔订单的收货地址/金额明细时使用。")
    public String getMyOrderDetail(
            @ToolParam(description = "订单号，通常顾客会直接提供，也可从 listMyOrders 的结果里取") String orderNo) {

        if (orderNo == null || orderNo.isBlank()) {
            return json(Map.of("error", "缺少订单号"));
        }
        try {
            R<AiOrderVo> resp = orderFeignClient.detail(uid, orderNo.trim());
            if (resp == null || resp.getCode() != 200 || resp.getData() == null) {
                return json(Map.of("error", resp == null ? "订单服务无响应" : resp.getMsg()));
            }
            return json(toOrderMap(resp.getData()));
        } catch (Exception e) {
            log.error("客服工具 getMyOrderDetail 执行失败 uid=" + uid + " orderNo=" + orderNo, e);
            return json(Map.of("error", "订单服务暂时不可用，请引导顾客稍后再试或联系人工客服"));
        }
    }

    // ==================== 私有方法 ====================

    /**
     * 订单 → 给模型看的精简结构（时间转成可读文本，商品项做条数限制）
     */
    private Map<String, Object> toOrderMap(AiOrderVo o) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("orderNo", o.getOrderNo());
        // 直接用订单服务算好的中文状态文案，模型不用再自己映射数字
        m.put("status", o.getStatusText());
        m.put("payStatus", o.getPayStatusText());
        m.put("totalAmount", o.getTotalAmount());
        if (o.getCreateTime() != null) {
            m.put("createTime", DateUtil.formatDateTime(o.getCreateTime()));
        }
        if (o.getReceiverName() != null) {
            m.put("receiverName", o.getReceiverName());
            m.put("receiverAddress", o.getReceiverAddress());
        }
        List<AiOrderItemVo> items = o.getItems();
        if (items != null && !items.isEmpty()) {
            List<Map<String, Object>> itemList = new ArrayList<>();
            for (AiOrderItemVo it : items.subList(0, Math.min(items.size(), MAX_ITEMS))) {
                Map<String, Object> im = new LinkedHashMap<>();
                im.put("productName", it.getProductName());
                im.put("spec", it.getAttrsText());
                im.put("price", it.getPrice());
                im.put("count", it.getCnt());
                itemList.add(im);
            }
            m.put("items", itemList);
        }
        return m;
    }

    private String json(Object o) {
        try {
            return objectMapper.writeValueAsString(o);
        } catch (Exception e) {
            return "{\"error\":\"工具结果序列化失败\"}";
        }
    }
}
