package com.yzg.sst.dto;

import com.jcraft.jsch.ChannelShell;
import com.jcraft.jsch.Session;
import com.yzg.sst.ssh.WsSshProxy;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.socket.WebSocketSession;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 隧道上下文 - 存储单个隧道的所有相关会话
 */
@Data
@Slf4j
public class TunnelContext {
    private final String tunnelId;
    private final AtomicLong frameIdCounter = new AtomicLong(10000L);

    // 通道会话的sessionId
    private String sessionId;

    // 设备端WebSocket会话
    private WebSocketSession deviceSession;

    // 浏览器端WebSocket会话
    private WebSocketSession browserSession;

    // SSH客户端通道（连接到SSH服务器）
    private WsSshProxy wsSshProxy;

    private Session jschSession;

    private ChannelShell channelShell;

    /**
     * 命令缓冲区 - 缓存用户输入直到收到换行符
     */
    private final StringBuilder commandBuffer = new StringBuilder();

    /**
     * 是否正在等待命令执行（避免重复执行）
     */
    private volatile boolean isCommandExecuting = false;

    public long getNextFrameId() {
        return frameIdCounter.incrementAndGet();
    }
}
