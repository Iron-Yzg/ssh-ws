package com.yzg.sst.util;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yzg.sst.dto.AliyunSshFrame;
import lombok.extern.slf4j.Slf4j;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * 消息包解析工具
 * 负责解析接收到的WebSocket消息包
 * @author yzg
 */
@Slf4j
public class MessageParser {

    private static final ObjectMapper objectMapper = new ObjectMapper();
    static {
        // 配置 ObjectMapper 允许数字前导零
        objectMapper.configure(JsonParser.Feature.ALLOW_NUMERIC_LEADING_ZEROS, true);
    }

    /**
     * 解析接收到的WebSocket消息包
     * 格式：2字节(JSON长度) + JSON头部 + 负载数据
     *
     * @param buffer 消息缓冲区
     * @return 解析后的消息对象
     */
    public static ParsedMessage parseWebSocketMessage(ByteBuffer buffer) {
        try {
            buffer.order(ByteOrder.BIG_ENDIAN);

            // 1. 读取JSON长度（2字节）
            if (buffer.remaining() < 2) {
                throw new IllegalArgumentException("消息长度不足，无法解析JSON长度");
            }
            short jsonLength = buffer.getShort();

            // 2. 验证JSON长度
            if (jsonLength < 0 || jsonLength > buffer.remaining()) {
                throw new IllegalArgumentException("JSON长度无效: " + jsonLength);
            }

            // 3. 读取JSON头部
            if (buffer.remaining() < jsonLength) {
                throw new IllegalArgumentException("消息长度不足，无法解析JSON头部");
            }
            byte[] jsonBytes = new byte[jsonLength];
            buffer.get(jsonBytes);
            String jsonHeader = new String(jsonBytes);

            // 4. 读取负载数据（剩余部分）
            int remaining = buffer.remaining();
            byte[] payload = null;
            if (remaining > 0) {
                payload = new byte[remaining];
                buffer.get(payload);
            }

            log.debug("解析WebSocket消息成功: jsonLength={}, payloadLength={}",
                    jsonLength, payload != null ? payload.length : 0);

            return new ParsedMessage(jsonHeader, payload);
        } catch (Exception e) {
            log.error("解析WebSocket消息失败", e);
            throw new RuntimeException("解析WebSocket消息失败", e);
        }
    }

    /**
     * 解析JSON头部为SDK消息对象
     *
     * @param jsonHeader JSON头部字符串
     * @return SDK消息对象
     */
    public static AliyunSshFrame parseSDKMessage(String jsonHeader) {
        try {
            return objectMapper.readValue(jsonHeader, AliyunSshFrame.class);
        } catch (Exception e) {
            log.error("解析SDK消息失败: {}", jsonHeader, e);
            throw new RuntimeException("解析SDK消息失败: " + e.getMessage(), e);
        }
    }

    /**
     * 解析后的消息结构
     */
    public static class ParsedMessage {
        private final String jsonHeader;
        private final byte[] payload;

        public ParsedMessage(String jsonHeader, byte[] payload) {
            this.jsonHeader = jsonHeader;
            this.payload = payload;
        }

        public byte[] getPayload() {
            return payload;
        }

        /**
         * 获取解析后的SDK消息对象
         */
        public AliyunSshFrame getSDKMessage() {
            return parseSDKMessage(jsonHeader);
        }
    }
}