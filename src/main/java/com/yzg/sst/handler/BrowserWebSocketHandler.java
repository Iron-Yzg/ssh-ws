package com.yzg.sst.handler;

import cn.hutool.extra.ssh.ChannelType;
import cn.hutool.extra.ssh.JschUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yzg.sst.dto.TunnelContext;
import com.yzg.sst.service.SSHService;
import com.yzg.sst.service.TunnelRegistry;
import com.yzg.sst.ssh.BrowserOutputStream;
import com.yzg.sst.ssh.CustomProxyOutputStream;
import com.yzg.sst.ssh.WsSshProxy;
import com.yzg.sst.util.SdkFrame;
import com.jcraft.jsch.ChannelShell;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.Session;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.Properties;

/**
 * 浏览器端WebSocket处理器
 * 处理浏览器的SSH连接请求和SSH消息发送
 *
 * 【核心功能】:
 * 1. 处理浏览器WebSocket连接建立/断开
 * 2. 解析浏览器SSH登录消息并建立SSH连接
 * 3. 将浏览器输入转发给SSH服务器
 * 4. 将SSH服务器输出实时转发给浏览器
 *
 * 【架构优化】:
 * - SSH输入流监听线程已迁移到TunnelContext管理
 * - 命令缓冲区机制避免每个字符都执行命令
 * - BrowserOutputStream实时转发SSH输出
 * - 非阻塞设计，提升响应性能
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BrowserWebSocketHandler extends AbstractWebSocketHandler {

    public static final ObjectMapper objectMapper = new ObjectMapper();

    private final TunnelRegistry tunnelRegistry;
    private final SSHService sshService;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String tunnelId = (String) session.getAttributes().get("tunnelId");
        String sessionId = session.getId();

        log.info("浏览器连接建立: sessionId={}, tunnelId={}", sessionId, tunnelId);

        // 注册浏览器会话
        tunnelRegistry.registerBrowserSession(tunnelId, session);
        CustomProxyOutputStream outputToSdk = new CustomProxyOutputStream(tunnelRegistry.getContext(tunnelId));
        WsSshProxy proxy = new WsSshProxy(outputToSdk);
        tunnelRegistry.registerWsSshProxy(tunnelId, proxy);

        // 发送连接确认消息
        session.sendMessage(new TextMessage("{\"type\": \"connected\"}"));
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        String tunnelId = (String) session.getAttributes().get("tunnelId");
        String sessionId = session.getAttributes().get("sessionId").toString();
        String payload = message.getPayload();

        log.debug("浏览器发送文本消息: tunnelId={}, length={}", tunnelId, payload.length());

        // 解析浏览器消息
        JsonNode root = objectMapper.readTree(payload);
        String msgId = root.get("msg_id").asText();
        int msgType = root.get("msg_type").asInt();

        // 如果是登录消息，启动SSH连接
        if (StringUtils.startsWith(msgId, "MSG_LOGIN")) {
            JsonNode authData = objectMapper.readTree(root.get("payload").asText());
            String username = authData.get("username").asText();
            String password = authData.get("password").asText();

            log.info("SSH登录请求: tunnelId={}, username={}", tunnelId, username);
            sshService.startJschThread(session, tunnelId, username, password);
        } else {
            log.debug("转发消息到设备SDK: tunnelId={}, msgType={}", tunnelId, msgType);
            // 其他消息转发给设备SDK
            forwardToDevice(tunnelId, sessionId, payload, msgType);
        }
    }

    /**
     * 转发消息到设备SDK
     */
    private void forwardToDevice(String tunnelId, String sessionId, String payload, int msgType) {
        try {
            // 获取设备会话
            WebSocketSession deviceSession = tunnelRegistry.getDeviceSession(tunnelId);
            if (deviceSession == null || !deviceSession.isOpen()) {
                log.warn("设备SDK未连接，无法发送消息: tunnelId={}", tunnelId);
                return;
            }

            // 获取隧道上下文
            TunnelContext ctx = tunnelRegistry.getContext(tunnelId);
            if (ctx == null) {
                log.warn("隧道上下文不存在: tunnelId={}", tunnelId);
                return;
            }
            ChannelShell channelShell = ctx.getChannelShell();

            JsonNode payloadNode = objectMapper.readTree(payload);
            // 数据消息，有payload
            String payloadStr = payloadNode.get("payload").asText();

            // 获取递增的frameId
            long frameId = ctx.getNextFrameId();
            // 转换消息类型到frameType
            int frameType = SdkFrame.getFrameType(msgType);
            // 包装消息并发送到设备SDK
            switch (msgType) {
                case 2, 3:
                    // 控制消息，无payload
                    deviceSession.sendMessage(new BinaryMessage(
                            SdkFrame.wrap(sessionId, frameId, frameType, null)));
                    break;
                case 4, 22, 256:
                    // 【优化】使用新的字符输入处理方法
                    if (channelShell != null && channelShell.isConnected()) {
                        OutputStream outputStream = channelShell.getOutputStream();
                        outputStream.write(payloadStr.getBytes());
                        outputStream.flush();
                    }
                    break;
                case 7:
                    JsonNode size = objectMapper.readTree(payloadStr);
                    if (channelShell != null && channelShell.isConnected()) {
                        // 动态调整 PTY 尺寸
                        int cols = size.get("columns").asInt();
                        int rows = size.get("lines").asInt();
                        channelShell.setPtySize(cols, rows, 0, 0);
                        log.info("终端窗口已同步调整为: {}x{}", rows, cols);
                    }
                    break;
                default:
                    log.warn("未知的msgType: {}", msgType);
                    break;
            }

            log.debug("消息已发送到设备SDK: tunnelId={}, sessionId={}, frameId={}, frameType={}",
                    tunnelId, sessionId, frameId, frameType);

        } catch (IOException e) {
            log.error("发送消息到设备SDK失败: tunnelId={}, sessionId={}", tunnelId, sessionId, e);
        }
    }

    @Override
    protected void handleBinaryMessage(WebSocketSession session, BinaryMessage message) throws Exception {
        String tunnelId = (String) session.getAttributes().get("tunnelId");
        log.warn("浏览器发送了二进制消息，但浏览器通常只发送文本消息: tunnelId={}, size={}",
                tunnelId, message.getPayload().remaining());

        // 二进制消息直接透传到设备SDK
        forwardToDeviceBinary(tunnelId, message.getPayload());
    }

    /**
     * 二进制消息转发到设备SDK
     */
    private void forwardToDeviceBinary(String tunnelId, ByteBuffer payload) {
        try {
            WebSocketSession deviceSession = tunnelRegistry.getDeviceSession(tunnelId);
            if (deviceSession != null && deviceSession.isOpen()) {
                deviceSession.sendMessage(new BinaryMessage(payload));
                log.debug("二进制消息已透传到设备SDK: tunnelId={}", tunnelId);
            }
        } catch (IOException e) {
            log.error("透传二进制消息到设备SDK失败: tunnelId={}", tunnelId, e);
        }
    }

    @Override
    protected void handlePongMessage(WebSocketSession session, PongMessage message) throws Exception {
        String tunnelId = (String) session.getAttributes().get("tunnelId");
        log.debug("收到浏览器Pong消息: tunnelId={}", tunnelId);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
        String tunnelId = (String) session.getAttributes().get("tunnelId");
        String sessionId = session.getAttributes().get("sessionId").toString();

        log.info("浏览器连接关闭: sessionId={}, tunnelId={}, status={}", sessionId, tunnelId, status);

        // 注销浏览器会话
        tunnelRegistry.unregisterBrowserSession(tunnelId);

        // 【优化】SSH输入流监听线程会在closeWsSshProxy中自动停止
        // 无需手动调用stopInputStreamReader()

        // 通知设备SDK浏览器已断开
        WebSocketSession deviceSession = tunnelRegistry.getDeviceSession(tunnelId);
        if (deviceSession != null && deviceSession.isOpen()) {
            try {
                TunnelContext ctx = tunnelRegistry.getContext(tunnelId);
                long frameId = ctx != null ? ctx.getNextFrameId() : 0;
                deviceSession.sendMessage(new BinaryMessage(
                        SdkFrame.wrap(sessionId, frameId, 3, null)));

                tunnelRegistry.closeWsSshProxy(tunnelId);
            } catch (IOException e) {
                log.error("通知设备SDK浏览器断开失败: tunnelId={}", tunnelId, e);
            }
        }
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) throws Exception {
        String tunnelId = (String) session.getAttributes().get("tunnelId");
        log.error("浏览器传输错误: tunnelId={}, error={}", tunnelId, exception.getMessage(), exception);
    }
}
