package com.yzg.sst.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 隧道服务配置属性
 * @author yzg
 */
@Data
@Component
@ConfigurationProperties(prefix = "tunnel")
public class TunnelProperties {

    /**
     * WebSocket配置
     */
    private WebSocket websocket = new WebSocket();

    /**
     * Token配置
     */
    private Token token = new Token();

    /**
     * 浏览器配置
     */
    private Browser browser = new Browser();

    @Data
    public static class WebSocket {
        /**
         * WebSocket主机地址
         */
        private String host = "localhost";

        /**
         * WebSocket端口
         */
        private Integer port = 8080;

        /**
         * WebSocket协议 ws/wss
         */
        private String schema = "ws";

        /**
         * 上下文路径前缀（与server.servlet.context-path一致）
         */
        private String contextPath = "";
    }

    @Data
    public static class Token {
        /**
         * Token过期时间（秒），默认7天
         */
        private Integer expire = 604800;
    }

    @Data
    public static class Browser {
        /**
         * 浏览器空闲超时时间（毫秒），默认30分钟
         */
        private Long timeout = 1800000L;
    }
}
