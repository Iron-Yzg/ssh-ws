package com.yzg.sst.service;

import com.yzg.sst.dto.TunnelContext;
import com.yzg.sst.ssh.WsSshProxy;
import com.jcraft.jsch.ChannelShell;
import com.jcraft.jsch.Session;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 隧道统一注册管理器
 * 管理同一个tunnelId下的所有会话对象：
 * - 设备端WebSocket会话
 * - 浏览器端WebSocket会话
 * - SSH客户端通道(ClientSession)
 * - SSH服务端IoSession
 *
 * 所有数据存储在内存中，不依赖数据库
 */
@Slf4j
@Component
public class TunnelRegistry {

    /**
     * tunnelId -> 隧道上下文
     */
    private final ConcurrentHashMap<String, TunnelContext> TunnelContexts = new ConcurrentHashMap<>();

    // ==================== 隧道上下文操作 ====================

    /**
     * 获取或创建隧道上下文
     */
    public TunnelContext getOrCreateContext(String tunnelId) {
        return TunnelContexts.computeIfAbsent(tunnelId, TunnelContext::new);
    }

    /**
     * 获取隧道上下文
     */
    public TunnelContext getContext(String tunnelId) {
        return TunnelContexts.get(tunnelId);
    }

    /**
     * 删除隧道上下文
     */
    public void removeContext(String tunnelId) {
        TunnelContext ctx = TunnelContexts.remove(tunnelId);
    }

    // ==================== 设备端WebSocket操作 ====================

    /**
     * 注册设备端WebSocket会话
     */
    public void registerDeviceSession(String tunnelId, WebSocketSession session) {
        TunnelContext ctx = getOrCreateContext(tunnelId);
        ctx.setDeviceSession(session);
        log.info("注册设备会话: tunnelId={}, sessionId={}", tunnelId, session.getId());
    }

    /**
     * 注销设备端WebSocket会话
     */
    public void unregisterDeviceSession(String tunnelId) {
        TunnelContext ctx = TunnelContexts.get(tunnelId);
        if (ctx != null) {
            ctx.setDeviceSession(null);
            log.info("注销设备会话: tunnelId={}", tunnelId);
        }
    }

    /**
     * 获取设备端WebSocket会话
     */
    public WebSocketSession getDeviceSession(String tunnelId) {
        TunnelContext ctx = TunnelContexts.get(tunnelId);
        return ctx != null ? ctx.getDeviceSession() : null;
    }

    // ==================== 浏览器端WebSocket操作 ====================

    /**
     * 注册浏览器端WebSocket会话
     */
    public void registerBrowserSession(String tunnelId, WebSocketSession session) {
        TunnelContext ctx = getOrCreateContext(tunnelId);
        ctx.setBrowserSession(session);
        ctx.setSessionId(session.getAttributes().get("sessionId").toString());
        log.info("注册浏览器会话: tunnelId={}, sessionId={}", tunnelId, session.getId());
    }

    /**
     * 注销浏览器端WebSocket会话
     */
    public void unregisterBrowserSession(String tunnelId) {
        TunnelContext ctx = TunnelContexts.get(tunnelId);
        if (ctx != null) {
            ctx.setBrowserSession(null);
            ctx.setSessionId(null);
            log.info("注销浏览器会话: tunnelId={}", tunnelId);
        }
    }

    /**
     * 获取浏览器端WebSocket会话
     */
    public WebSocketSession getBrowserSession(String tunnelId) {
        TunnelContext ctx = TunnelContexts.get(tunnelId);
        return ctx != null ? ctx.getBrowserSession() : null;
    }

    // ==================== SSH客户端通道操作 ====================

    /**
     * 注册SSH客户端通道
     */
    public void registerWsSshProxy(String tunnelId, WsSshProxy wsSshProxy) {
        TunnelContext ctx = getOrCreateContext(tunnelId);
        ctx.setWsSshProxy(wsSshProxy);
    }

    /**
     * 获取SSH客户端通道
     */
    public WsSshProxy getWsSshProxy(String tunnelId) {
        TunnelContext ctx = TunnelContexts.get(tunnelId);
        return ctx != null ? ctx.getWsSshProxy() : null;
    }

    /**
     * 关闭SSH客户端通道
     */
    public void closeWsSshProxy(String tunnelId) {
        TunnelContext ctx = TunnelContexts.get(tunnelId);
        if (ctx != null && ctx.getWsSshProxy() != null) {
            try {
                ctx.getWsSshProxy().close();
                log.info("关闭SSH客户端通道: tunnelId={}", tunnelId);
            } catch (Exception e) {
                log.error("关闭SSH客户端通道失败: tunnelId={}, error={}", tunnelId, e.getMessage());
            }
            ctx.setWsSshProxy(null);
            ctx.setJschSession(null);
            ctx.setChannelShell(null);
        }
    }

    // ==================== SSH服务端IoSession操作 ====================

    /**
     * 注册SSH服务端Session
     */
    public void registerJschSession(String tunnelId, Session session) {
        TunnelContext ctx = getOrCreateContext(tunnelId);
        ctx.setJschSession(session);
        log.info("注册SSH Session: tunnelId={}, SessionId={}", tunnelId, session.getUserName());
    }

    /**
     * 获取SSH服务端IoSession
     */
    public Session getJschSession(String tunnelId) {
        TunnelContext ctx = TunnelContexts.get(tunnelId);
        return ctx != null ? ctx.getJschSession() : null;
    }

    /**
     * 注销SSH服务端IoSession
     */
    public void unregisterJschSession(String tunnelId) {
        TunnelContext ctx = TunnelContexts.get(tunnelId);
        if (ctx != null) {
            ctx.setJschSession(null);
        }
        log.info("注销SSH schSession: tunnelId={}", tunnelId);
    }

    /**
     * 注册SSH服务端IoSession
     */
    public void registerChannel(String tunnelId, ChannelShell shell) {
        TunnelContext ctx = getOrCreateContext(tunnelId);
        ctx.setChannelShell(shell);

        log.info("注册SSH Channel: tunnelId={}, Channel={}", tunnelId, shell.getId());
    }

    public ChannelShell getChannel(String tunnelId) {
        TunnelContext ctx = TunnelContexts.get(tunnelId);
        return ctx != null ? ctx.getChannelShell() : null;
    }

    /**
     * 注销SSH服务端IoSession
     */
    public void unregisterChannel(String tunnelId) {
        TunnelContext ctx = TunnelContexts.get(tunnelId);
        if (ctx != null) {
            ctx.setChannelShell(null);
        }
        log.info("注销SSH Channel: tunnelId={}", tunnelId);
    }
}
