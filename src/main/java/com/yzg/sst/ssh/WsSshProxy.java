package com.yzg.sst.ssh;

import com.jcraft.jsch.Proxy;
import com.jcraft.jsch.SocketFactory;
import lombok.extern.slf4j.Slf4j;

import java.io.*;
import java.net.Socket;

/**
 * WebSocket SSH代理 - 设备SDK与JSCH之间的桥梁
 *
 * 【核心作用】: 实现JSCH Proxy接口，作为SSH客户端与设备WebSocket之间的代理
 *
 * 【数据流向】:
 * 设备SDK → CustomProxyOutputStream → WsSshProxy → JSCH → SSH服务器
 * SSH服务器 → JSCH → WsSshProxy → PipedOutputStream → PipedInputStream → JSCH
 *
 * 【架构设计】:
 * - 双向数据通道：设备SDK ↔ JSCH
 * - 使用管道流(PipedStream)连接JSCH的输入输出
 * - CustomProxyOutputStream处理JSCH到SDK的输出
 * - receiveFromSdk()方法处理SDK到JSCH的输入
 *
 * 【触发场景】:
 * 1. SSH握手阶段：JSCH通过getInputStream()读取设备SDK的握手数据
 * 2. 数据传输：JSCH通过getOutputStream()发送数据给设备SDK
 * 3. 设备响应：设备SDK通过receiveFromSdk()发送响应给JSCH
 *
 * 【使用位置】: BrowserWebSocketHandler.startJschThread() 第98行
 * jschSession.setProxy(proxy); // 将代理设置到JSCH会话
 */
@Slf4j
public class WsSshProxy implements Proxy {
    /**
     * 【输入流】从SDK读取数据，供JSCH消费
     * 管道输入端：设备SDK → outputToJsch → inputStreamFromSdk → JSCH
     */
    private final PipedInputStream inputStreamFromSdk;

    /**
     * 【输出流】写入数据到管道，供SDK读取
     * 管道输出端：设备SDK从outputToJsch读取，JSCH写入到inputStreamFromSdk
     */
    private final PipedOutputStream outputToJsch;

    /**
     * 【输出流】JSCH发送数据给设备SDK
     * 实际类型：CustomProxyOutputStream
     */
    private final CustomProxyOutputStream outputToSdk;

    /**
     * 构造方法，初始化双向数据通道
     *
     * @param outputToSdk 用于JSCH向SDK发送数据的输出流
     * @throws IOException 管道创建失败时抛出
     *
     * 【初始化逻辑】:
     * 1. 创建管道输出端(outputToJsch)和输入端(inputStreamFromSdk)
     * 2. 设置64KB大缓冲区，防止高并发时阻塞
     * 3. 保存SDK输出流引用，供getOutputStream()返回
     */
    public WsSshProxy(CustomProxyOutputStream outputToSdk) throws IOException {
        // 【管道设计】使用PipedStream实现线程间通信
        // 64KB缓冲区：平衡内存使用与性能，避免小缓冲区导致频繁阻塞
        this.outputToJsch = new PipedOutputStream();
        this.inputStreamFromSdk = new PipedInputStream(outputToJsch, 1024 * 64);
        this.outputToSdk = outputToSdk;
    }

    /**
     * 【核心方法】接收设备SDK数据并转发给JSCH
     *
     * 【调用场景】: 设备WebSocketHandler收到SDK消息后，调用此方法
     * 【数据流向】: 设备SDK → receiveFromSdk() → 管道输出 → JSCH读取
     *
     * 【处理逻辑】:
     * 1. 将SDK数据写入管道输出流
     * 2. 刷新管道，确保JSCH能立即读取
     * 3. 记录日志，便于调试
     *
     * 【线程安全】: 使用synchronized防止多线程并发写入管道
     *
     * @param data 设备SDK发送的SSH协议数据
     */
    public void receiveFromSdk(byte[] data) {
        // 【同步机制】防止多线程同时写入管道导致数据混乱
        synchronized (this) {
            try {
                if (outputToJsch != null) {
                    // 【数据转发】将SDK数据写入管道，供JSCH读取
                    outputToJsch.write(data);
                    outputToJsch.flush(); // 立即刷新，让JSCH能及时读取

                    // 【调试日志】记录数据流向和内容
//                    log.info("SDK -> JSCH: {} bytes, data:{}", data.length, MessageParser.bytesToHex(data));
                }
            } catch (IOException e) {
                // 【错误处理】管道写入失败是严重错误，会导致SSH通道死亡
                log.error("CRITICAL: Pipe write failed, channel will die: " + e.getMessage(), e);
                // 不主动关闭管道，让JSCH自己感知错误并处理
            }
        }
    }

    /**
     * 【JSCH回调】连接建立（空实现）
     *
     * 【说明】: JSCH在SSH握手阶段调用，当前为空实现
     * 原因是使用WebSocket代理，不需要真正的Socket连接
     *
     * @param socket_factory Socket工厂（未使用）
     * @param host 目标主机（未使用）
     * @param port 目标端口（未使用）
     * @param timeout 连接超时（未使用）
     * @throws Exception 连接异常（当前不抛出）
     */
    @Override
    public void connect(SocketFactory socket_factory, String host, int port, int timeout) throws Exception {
        // 空实现：WebSocket代理不需要真正的Socket连接
    }

    /**
     * 【JSCH调用】获取输入流，读取设备SDK数据
     *
     * 【调用时机】: JSCH需要从设备读取SSH握手/响应数据时
     * 【返回】: 连接到管道的输入流，包含SDK发送的数据
     *
     * @return 管道输入流，连接设备SDK → JSCH的数据通道
     */
    @Override
    public InputStream getInputStream() { return inputStreamFromSdk; }

    /**
     * 【JSCH调用】获取输出流，向设备SDK发送数据
     *
     * 【调用时机】: JSCH需要向设备发送SSH握手/数据时
     * 【返回】: CustomProxyOutputStream，将数据转发给设备WebSocket
     *
     * @return 输出流，用于JSCH → SDK的数据传输
     */
    @Override
    public OutputStream getOutputStream() { return outputToSdk; }

    /**
     * 【JSCH调用】获取Socket对象（返回null）
     *
     * 【说明】: WebSocket代理不依赖真实Socket，返回null
     *
     * @return null（WebSocket代理无真实Socket）
     */
    @Override
    public Socket getSocket() { return null; }

    /**
     * 【资源清理】关闭代理，清理管道资源
     *
     * 【调用时机】: SSH会话结束时，BrowserWebSocketHandler调用
     * 【清理内容】: 关闭输入输出管道流
     *
     * 【注意事项】: 按照管道流的关闭顺序，先关闭输出再关闭输入
     */
    @Override
    public void close() {
        try {
            // 【关闭顺序】先关闭输出流，再关闭输入流
            if (outputToJsch != null) {
                outputToJsch.close();
            }
            if (inputStreamFromSdk != null) {
                inputStreamFromSdk.close();
            }
            log.debug("WsSshProxy已关闭");
        } catch (IOException e) {
            log.error("关闭WsSshProxy失败", e);
        }
    }
}
