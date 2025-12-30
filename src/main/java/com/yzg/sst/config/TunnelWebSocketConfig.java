package com.yzg.sst.config;

import com.yzg.sst.handler.DeviceWebSocketHandler;
import com.yzg.sst.handler.TunnelHandshakeInterceptor;
import com.yzg.sst.handler.BrowserWebSocketHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * WebSocket配置类
 * @author yzg
 */
@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class TunnelWebSocketConfig implements WebSocketConfigurer {

    private final BrowserWebSocketHandler browserWebSocketHandler;
    private final DeviceWebSocketHandler deviceWebSocketHandler;
    private final TunnelHandshakeInterceptor tunnelHandshakeInterceptor;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        // 设备端连接路径: /tunnel/{tunnelId}/dest
        registry.addHandler(deviceWebSocketHandler, "/tunnel/{tunnelId}/dest")
                .addInterceptors(tunnelHandshakeInterceptor)
                .setAllowedOrigins("*");

        // 浏览器端连接路径: /tunnel/{tunnelId}/browser
        registry.addHandler(browserWebSocketHandler, "/tunnel/{tunnelId}/browser")
                .addInterceptors(tunnelHandshakeInterceptor)
                .setAllowedOrigins("*");
    }
}
