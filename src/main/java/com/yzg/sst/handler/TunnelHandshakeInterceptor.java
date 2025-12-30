package com.yzg.sst.handler;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.StrUtil;
import com.yzg.sst.config.TunnelProperties;
import com.yzg.sst.service.TunnelRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * WebSocket握手拦截器
 *
 * 连接路径：
 * - 设备端: /tunnel/{tunnelId}/dest (Token通过Header tunnel-access-token传递)
 * - 浏览器端: /tunnel/{tunnelId}/source (只验证tunnel存在且设备已连接)
 *
 * @author yzg
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TunnelHandshakeInterceptor implements HandshakeInterceptor {

    private final TunnelRegistry tunnelRegistry;
    private final TunnelProperties tunnelProperties;

    /**
     * 设备端Token Header名称
     */
    private static final String TUNNEL_ACCESS_TOKEN_HEADER = "tunnel-access-token";

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Map<String, Object> attributes) throws Exception {

        String path = request.getURI().getPath();
        HttpHeaders headers = request.getHeaders();

        log.info("WebSocket握手请求: path={}", path);

        // 获取context-path
        String contextPath = tunnelProperties.getWebsocket().getContextPath();
        if (contextPath == null) {
            contextPath = "";
        }

        // 设备端连接路径匹配：{contextPath}/tunnel/{tunnelId}/dest
        Pattern devicePathPattern = Pattern.compile(Pattern.quote(contextPath) + "/tunnel/([a-zA-Z0-9-]+)/dest");
        // 浏览器端连接路径匹配：{contextPath}/tunnel/{tunnelId}/browser
        Pattern browserPathPattern = Pattern.compile(Pattern.quote(contextPath) + "/tunnel/([a-zA-Z0-9-]+)/browser");

        // 判断连接类型：设备端 or 浏览器端
        Matcher deviceMatcher = devicePathPattern.matcher(path);
        Matcher browserMatcher = browserPathPattern.matcher(path);

        if (deviceMatcher.matches()) {
            // 设备端连接 - 需要验证Token
            return handleDeviceHandshake(deviceMatcher.group(1), headers, attributes);
        } else if (browserMatcher.matches()) {
            // 浏览器端连接 - 只验证tunnel存在且设备已连接
            return handleBrowserHandshake(browserMatcher.group(1), attributes);
        }

        log.warn("未知的连接路径: {}, 期望格式: {}/tunnel/{{tunnelId}}/dest 或 {}/tunnel/{{tunnelId}}/browser",
                path, contextPath, contextPath);
        return false;
    }

    /**
     * 处理设备端握手
     * Token优先从Header获取，其次从查询参数获取
     */
    private boolean handleDeviceHandshake(String tunnelId, HttpHeaders headers, Map<String, Object> attributes) {
        // 优先从Header获取token
        String token = getHeaderValue(headers, TUNNEL_ACCESS_TOKEN_HEADER);

        if (StrUtil.isBlank(token)) {
            log.warn("设备连接缺少token: tunnelId={}", tunnelId);
            return false;
        }

        // 将会话信息存入attributes，供Handler使用
        attributes.put("tunnelId", tunnelId);
        attributes.put("clientType", "device");

        return true;
    }

    /**
     * 处理浏览器端握手
     * 只验证tunnel是否存在且设备是否已连接
     * SSH账号密码验证在WS连接建立后通过数据流由设备端SSH服务完成
     */
    private boolean handleBrowserHandshake(String tunnelId, Map<String, Object> attributes) {

        // 验证设备是否已连接
        if (tunnelRegistry.getDeviceSession(tunnelId) == null) {
            log.warn("浏览器连接失败: 设备未连接, tunnelId={}", tunnelId);
            return false;
        }

        // 将会话信息存入attributes
        attributes.put("tunnelId", tunnelId);
        attributes.put("clientType", "browser");
        attributes.put("sessionId", DateUtil.current());

        return true;
    }

    /**
     * 从Header获取值
     */
    private String getHeaderValue(HttpHeaders headers, String headerName) {
        List<String> values = headers.get(headerName);
        if (values != null && !values.isEmpty()) {
            return values.get(0);
        }
        return null;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler wsHandler, Exception exception) {
        if (exception != null) {
            log.error("WebSocket握手后发生异常", exception);
        }
    }
}
