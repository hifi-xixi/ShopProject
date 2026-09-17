package com.ecommerce.ai.memory;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 基于 Redis 的客服会话记忆
 *
 * <p>为什么不用 Spring AI 自带的 {@code MessageWindowChatMemory}：那个是纯内存的，服务重启/多实例部署就丢；
 * 而本项目的秒杀、热点都已在用 Redis，复用同一套 {@link StringRedisTemplate} 存会话记忆，
 * 既不引入新的序列化方式（项目里 Redis 一直只存字符串），又能自然支持多实例和重启存活。</p>
 *
 * <p>存储结构：key = {@code shop:ai:chat:{会话id}}，value = 消息数组的 JSON，
 * 每次写入刷新 TTL；超过 {@code maxMessages} 条时丢弃最早的消息，控制 token 成本。</p>
 *
 * <p>并发说明：同一个会话的对话是「用户问一句、客服答一句」的串行交互，
 * 因此这里没有做跨请求的加锁；不同会话的 key 天然隔离。</p>
 */
public class RedisChatMemory implements ChatMemory {

    private static final String KEY_PREFIX = "shop:ai:chat:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final int maxMessages;
    private final Duration ttl;

    public RedisChatMemory(StringRedisTemplate redisTemplate,
                           ObjectMapper objectMapper,
                           int maxMessages,
                           Duration ttl) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.maxMessages = Math.max(2, maxMessages);
        this.ttl = ttl;
    }

    @Override
    public void add(String conversationId, List<Message> messages) {
        if (!StringUtils.hasText(conversationId) || messages == null || messages.isEmpty()) {
            return;
        }
        List<Stored> history = read(conversationId);
        for (Message m : messages) {
            Stored s = toStored(m);
            // 只持久化有文本的 用户/助手/系统 消息；工具调用等中间消息不入库
            if (s != null) {
                history.add(s);
            }
        }
        // 只保留最近的 maxMessages 条
        if (history.size() > maxMessages) {
            history = new ArrayList<>(history.subList(history.size() - maxMessages, history.size()));
        }
        write(conversationId, history);
    }

    @Override
    public List<Message> get(String conversationId) {
        if (!StringUtils.hasText(conversationId)) {
            return Collections.emptyList();
        }
        List<Message> result = new ArrayList<>();
        for (Stored s : read(conversationId)) {
            Message m = toMessage(s);
            if (m != null) {
                result.add(m);
            }
        }
        return result;
    }

    @Override
    public void clear(String conversationId) {
        if (StringUtils.hasText(conversationId)) {
            redisTemplate.delete(key(conversationId));
        }
    }

    // ==================== 私有方法 ====================

    private String key(String conversationId) {
        return KEY_PREFIX + conversationId;
    }

    private List<Stored> read(String conversationId) {
        String json = redisTemplate.opsForValue().get(key(conversationId));
        if (!StringUtils.hasText(json)) {
            return new ArrayList<>();
        }
        try {
            Stored[] arr = objectMapper.readValue(json, Stored[].class);
            List<Stored> list = new ArrayList<>(arr.length);
            Collections.addAll(list, arr);
            return list;
        } catch (Exception e) {
            // 格式损坏（如版本升级）时直接丢弃旧记忆，不能因为历史数据让客服整体不可用
            return new ArrayList<>();
        }
    }

    private void write(String conversationId, List<Stored> history) {
        try {
            redisTemplate.opsForValue().set(key(conversationId), objectMapper.writeValueAsString(history), ttl);
        } catch (Exception e) {
            // 记忆写入失败不应让本次对话失败，最多是这轮对话不入历史
        }
    }

    private Stored toStored(Message m) {
        if (m == null || !StringUtils.hasText(m.getText())) {
            return null;
        }
        MessageType type = m.getMessageType();
        if (type != MessageType.USER && type != MessageType.ASSISTANT && type != MessageType.SYSTEM) {
            return null;
        }
        return new Stored(type.getValue(), m.getText());
    }

    private Message toMessage(Stored s) {
        if (s == null || !StringUtils.hasText(s.c)) {
            return null;
        }
        if (MessageType.USER.getValue().equals(s.t)) {
            return new UserMessage(s.c);
        }
        if (MessageType.ASSISTANT.getValue().equals(s.t)) {
            return new AssistantMessage(s.c);
        }
        if (MessageType.SYSTEM.getValue().equals(s.t)) {
            return new SystemMessage(s.c);
        }
        return null;
    }

    /**
     * Redis 里存的消息结构。字段名取短名是为了省空间，仅内部使用。
     */
    public static class Stored {

        /** 消息类型（USER / ASSISTANT / SYSTEM） */
        public String t;

        /** 消息文本 */
        public String c;

        public Stored() {
        }

        public Stored(String t, String c) {
            this.t = t;
            this.c = c;
        }
    }
}
