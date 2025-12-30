package com.yzg.sst.handler;

import com.yzg.sst.dto.AliyunSshFrame;
import com.yzg.sst.service.TunnelRegistry;
import com.yzg.sst.ssh.WsSshProxy;
import com.yzg.sst.util.MessageParser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;

import java.io.IOException;
import java.nio.ByteBuffer;

/**
 * 设备端WebSocket处理器
 * 处理设备SDK的消息收发
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DeviceWebSocketHandler extends AbstractWebSocketHandler {

    private final TunnelRegistry tunnelRegistry;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String tunnelId = (String) session.getAttributes().get("tunnelId");
        String sessionId = session.getId();

        log.info("设备SDK连接建立: sessionId={}, tunnelId={}", sessionId, tunnelId);
        // 注册设备会话
        tunnelRegistry.registerDeviceSession(tunnelId, session);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        String tunnelId = (String) session.getAttributes().get("tunnelId");
        log.debug("设备SDK发送文本消息: tunnelId={}, length={}", tunnelId, message.getPayload().length());

        // 设备端文本消息直接透传到浏览器
        WebSocketSession browserSession = tunnelRegistry.getBrowserSession(tunnelId);
        if (browserSession != null && browserSession.isOpen()) {
            browserSession.sendMessage(message);
        }
    }

    @Override
    protected void handleBinaryMessage(WebSocketSession session, BinaryMessage message) throws Exception {
        String tunnelId = (String) session.getAttributes().get("tunnelId");
        ByteBuffer payload = message.getPayload();

        log.debug("设备SDK发送二进制消息: tunnelId={}, size={}", tunnelId, payload.remaining());

        try {
            // 解析SDK消息包
            MessageParser.ParsedMessage parsedMessage = MessageParser.parseWebSocketMessage(payload);
            AliyunSshFrame sdkMessage = parsedMessage.getSDKMessage();
            byte[] payloadData = parsedMessage.getPayload();
            // 根据消息类型路由到不同的目标
            routeDeviceMessage(tunnelId, sdkMessage, payloadData);

        } catch (Exception e) {
            log.error("解析设备SDK消息失败: tunnelId={}, error={}", tunnelId, e.getMessage(), e);
            // 解析失败时直接透传到浏览器
            WebSocketSession browserSession = tunnelRegistry.getBrowserSession(tunnelId);
            if (browserSession != null && browserSession.isOpen()) {
                browserSession.sendMessage(message);
            }
        }
    }

    /**
     * 根据SDK消息类型路由到不同目标
     */
    private void routeDeviceMessage(String tunnelId, AliyunSshFrame sdkMessage, byte[] payloadData) {
        // 如果是SSH响应消息且有frameId和payload
        switch (sdkMessage.getFrameType()) {
            case 1, 3 -> forwardToBrowser(tunnelId, payloadData);
            case 4 -> {
                // 【关键修复】区分阶段处理 + 粘包拆分：
                // 1. SSH握手阶段：SSH服务器响应 -> JSch (通过WsSshProxy)
                // 2. Shell执行阶段：SSH服务器输出 -> 浏览器 (直接显示)

                WsSshProxy wsSshProxy = tunnelRegistry.getWsSshProxy(tunnelId);
                if (wsSshProxy != null) {
                    wsSshProxy.receiveFromSdk(payloadData);
                }
            }
        }
    }

    /**
     * 转发数据到浏览器
     */
    private void forwardToBrowser(String tunnelId, byte[] data) {
        try {
            WebSocketSession browserSession = tunnelRegistry.getBrowserSession(tunnelId);
            if (browserSession != null && browserSession.isOpen() && data != null) {
                // 将SSH Shell数据作为文本消息发送到浏览器
                browserSession.sendMessage(new TextMessage(data));
                log.info("转发SSH Shell数据到浏览器: tunnelId={}, size={}", tunnelId, data.length);
            } else {
                log.warn("浏览器端未连接，无法发送SSH数据: tunnelId={}", tunnelId);
            }
        } catch (IOException e) {
            log.error("发送SSH数据到浏览器端失败: tunnelId={}", tunnelId, e);
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
        String tunnelId = (String) session.getAttributes().get("tunnelId");
        String sessionId = session.getId();

        log.info("设备SDK连接关闭: sessionId={}, tunnelId={}, status={}", sessionId, tunnelId, status);

        // 注销设备会话
        tunnelRegistry.unregisterDeviceSession(tunnelId);

        // 通知浏览器设备已断开
        WebSocketSession browserSession = tunnelRegistry.getBrowserSession(tunnelId);
        if (browserSession != null && browserSession.isOpen()) {
            try {
                browserSession.sendMessage(new TextMessage("{\"type\":\"device_disconnected\"}"));
            } catch (IOException e) {
                log.error("通知浏览器设备断开失败: tunnelId={}", tunnelId, e);
            }
        }
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) throws Exception {
        String tunnelId = (String) session.getAttributes().get("tunnelId");
        log.error("设备SDK传输错误: tunnelId={}, error={}", tunnelId, exception.getMessage(), exception);
    }
}
