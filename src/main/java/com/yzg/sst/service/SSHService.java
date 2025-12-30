package com.yzg.sst.service;

import cn.hutool.extra.ssh.ChannelType;
import cn.hutool.extra.ssh.JschUtil;
import com.jcraft.jsch.ChannelShell;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.Session;
import com.yzg.sst.dto.TunnelContext;
import com.yzg.sst.ssh.BrowserOutputStream;
import com.yzg.sst.ssh.CustomProxyOutputStream;
import com.yzg.sst.ssh.WsSshProxy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.Properties;

/**
 * Token验证服务
 * 注意：过期判断通过Redis TTL自动管理，key不存在即为过期
 * @author yzg
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SSHService {

    private final TunnelRegistry tunnelRegistry;

    /**
     * 启动Jsch线程
     * @param browserSession 浏览器会话
     * @param tunnelId 隧道ID
     * @param username 用户名
     * @param password 密码
     */
    @Async("sshExecutor")
    public void startJschThread(WebSocketSession browserSession, String tunnelId, String username, String password) {
        try {
            WebSocketSession sdkSession = tunnelRegistry.getDeviceSession(tunnelId);
            if (sdkSession == null) throw new Exception("SDK not online");

            JSch jsch = new JSch();

            Session jschSession = JschUtil.createSession(jsch, "localhost", 22, username);

            // 1. 创建代理并将数据导向 SDK 的 WebSocket
            WsSshProxy proxy = tunnelRegistry.getWsSshProxy(tunnelId);
            if (proxy == null) {
                CustomProxyOutputStream outputToSdk = new CustomProxyOutputStream(tunnelRegistry.getContext(tunnelId));
                proxy = new WsSshProxy(outputToSdk);
                tunnelRegistry.registerWsSshProxy(tunnelId, proxy);
            }

            jschSession.setProxy(proxy);
            jschSession.setPassword(password);
            // 使用 Properties 对象进行配置
            Properties config = new Properties();
            config.put("StrictHostKeyChecking", "no");
            // 显式指定认证顺序
            config.put("PreferredAuthentications", "password,keyboard-interactive,publickey");
            jschSession.setConfig(config);

            // 设置会话超时
            jschSession.setTimeout(30000);
            // 2. 这一步会触发 Proxy.getOutputStream().write()，即开始握手
            jschSession.connect(30000);

            tunnelRegistry.registerJschSession(tunnelId, jschSession);
            // 3. 握手成功后，打开 Shell 通道
            ChannelShell channel = (ChannelShell) JschUtil.createChannel(jschSession, ChannelType.SHELL);
            // 【关键修复】不设置 PTY - 某些 SSH 服务器对 PTY 有严格要求
            // 我们先尝试无 PTY 连接，如果需要再添加
            channel.setPty(true);
            channel.setPtyType("xterm");
            channel.setPtySize( 120, 40, 0, 0);

            // 4. 【关键修复】创建双向流处理SSH输入输出
            TunnelContext context = tunnelRegistry.getContext(tunnelId);

            // 设置输出流：SSH服务器输出 → 浏览器WebSocket
            channel.setOutputStream(new BrowserOutputStream(context));

            log.info("连接SSH通道: tunnelId={}, host={}", tunnelId, jschSession.getHost());
            channel.connect();

            // 【优化】在registerChannel中自动启动SSH输入流监听线程
            tunnelRegistry.registerChannel(tunnelId, channel);
            // 告诉前端：登录成功，可以开始输入了
            browserSession.sendMessage(new TextMessage("{\"code\":0, \"msg\":\"login_success\"}"));
        } catch (JSchException e) {
            log.error("SSH连接失败: tunnelId={}", tunnelId, e);
            try {
                browserSession.sendMessage(new TextMessage("{\"code\": 500, \"msg\": \"账号或密码错误\"}"));
            } catch (IOException ioException) {
                log.error("发送错误消息到浏览器失败", ioException);
            }
        } catch (IOException e) {
            log.error("SSH连接失败: tunnelId={}", tunnelId, e);
        } catch (Exception e) {
            log.error("SSH连接失败: tunnelId={}", tunnelId, e);
        }
    }
}
