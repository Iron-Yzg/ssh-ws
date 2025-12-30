package com.yzg.sst.ssh;

import com.yzg.sst.dto.TunnelContext;
import com.yzg.sst.util.SdkFrame;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.io.OutputStream;
import java.util.Arrays;

/**
 * 自定义代理输出流 - 将JSCH数据转发给设备SDK
 *
 * 【核心作用】: 继承OutputStream，负责接收JSCH的SSH数据并转发给设备WebSocket
 *
 * 【数据流向】:
 * JSCH → CustomProxyOutputStream.write() → SdkFrame包装 → 设备WebSocket → 设备SDK
 *
 * 【触发场景】:
 * 1. JSCH需要向设备发送SSH握手数据时
 * 2. JSCH发送SSH协议指令和参数时
 * 3. 任何从JSCH到设备的输出都会经过此流
 *
 * 【包装协议】: 使用SdkFrame将SSH数据包装成平台自定义格式
 * - sessionId: 隧道会话ID
 * - frameId: 递增的帧ID
 * - frameType: 消息类型（4表示数据消息）
 * - payload: 原始SSH数据
 *
 * 【使用位置】: BrowserWebSocketHandler.startJschThread() 第52行
 * CustomProxyOutputStream outputToSdk = new CustomProxyOutputStream(tunnelRegistry.getContext(tunnelId));
 */
@Slf4j
public class CustomProxyOutputStream extends OutputStream {
    private final TunnelContext tunnelContext;

    /**
     * 构造方法，接收隧道上下文
     * @param tunnelContext 包含设备会话和会话ID的上下文对象
     */
    public CustomProxyOutputStream(TunnelContext tunnelContext) { this.tunnelContext = tunnelContext; }

    /**
     * 单字节写入方法，内部调用数组写入方法
     *
     * @param b 单个字节
     * @throws IOException 写入失败时抛出
     */
    @Override
    public void write(int b) throws IOException {
        write(new byte[]{(byte) b}, 0, 1);
    }

    /**
     * 【核心方法】接收JSCH数据并转发给设备SDK
     *
     * 【调用时机】: JSCH调用Proxy.getOutputStream().write()时
     * 【处理逻辑】:
     * 1. 提取JSCH输出数据
     * 2. 使用SdkFrame包装成平台协议格式
     * 3. 通过WebSocket发送到设备SDK
     *
     * 【数据格式】:
     * - 输入：原始SSH协议数据（JSCH输出）
     * - 输出：SdkFrame包装的二进制消息
     *
     * @param b JSCH输出的字节数组
     * @param off 起始偏移量
     * @param len 数据长度
     * @throws IOException 当设备会话无效或发送失败时抛出
     */
    @Override
    public void write(byte[] b, int off, int len) throws IOException {
        WebSocketSession deviceSession = tunnelContext.getDeviceSession();

        // 【数据提取】从JSCH输出中提取SSH数据
        byte[] sshData = Arrays.copyOfRange(b, off, off + len);

        // 【会话检查】确保设备会话有效
        if (deviceSession.isOpen()) {
            // 【协议包装】将SSH数据包装成平台自定义帧格式
            // frameId: 使用原子计数器递增，确保消息顺序
            // frameType: 4表示数据消息（区别于控制消息）
            // payload: 原始SSH协议数据
            byte[] wrap = SdkFrame.wrap(
                    tunnelContext.getSessionId(),    // 会话标识
                    tunnelContext.getNextFrameId(),  // 递增帧ID
                    4,                               // 数据消息类型
                    sshData                          // SSH协议数据
            );

            // 【发送数据】通过WebSocket发送给设备SDK
            deviceSession.sendMessage(new BinaryMessage(wrap, true));
        } else {
            // 【错误处理】设备会话无效，记录警告但不抛出异常
            log.warn("设备会话无效，无法发送JSCH输出数据");
        }
    }
}
