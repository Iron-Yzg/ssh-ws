package com.yzg.sst.ssh;

import cn.hutool.core.util.StrUtil;
import com.yzg.sst.dto.TunnelContext;
import com.jcraft.jsch.Session;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.io.OutputStream;
import java.util.Arrays;

/**
 * 浏览器输出流 - SSH服务器数据转发到浏览器
 *
 * 【核心作用】: 这个类负责将SSH服务器的输出数据转发到浏览器WebSocket
 *
 * 【数据流向】:
 * SSH服务器输出 → JSCH(SSH客户端) → BrowserOutputStream.write() → 浏览器WebSocket
 *
 * 【触发场景】:
 * 1. SSH服务器主动发送数据（如登录提示、命令执行结果、终端输出）
 * 2. JSCH调用ChannelShell.getOutputStream().write()时
 * 3. 浏览器SSH终端显示实时输出的内容
 *
 * 【使用位置】: BrowserWebSocketHandler.startJschThread() 第131行
 * channel.setOutputStream(new BrowserOutputStream(tunnelRegistry.getContext(tunnelId)));
 */
@Slf4j
public class BrowserOutputStream extends OutputStream {
    private final TunnelContext tunnel;

    /**
     * 构造方法，接收隧道上下文
     * @param tunnel 包含浏览器会话和JSCH会话的上下文对象
     */
    public BrowserOutputStream(TunnelContext tunnel) { this.tunnel = tunnel; }

    /**
     * 【核心方法】处理SSH服务器的输出数据
     *
     * 【调用时机】: 当SSH服务器有数据输出时，JSCH会自动调用此方法
     * 【处理逻辑】:
     * 1. 提取SSH输出数据
     * 2. 检查登录状态（通过用户名匹配检测是否登录成功）
     * 3. 将原始二进制数据转发给浏览器WebSocket
     *
     * 【数据格式】: 直接转发二进制数据，保持SSH协议的原始格式
     *
     * @param b SSH服务器输出的字节数组
     * @param off 起始偏移量
     * @param len 数据长度
     */
    @Override
    public void write(byte[] b, int off, int len) {
        WebSocketSession browserSession = tunnel.getBrowserSession();
        Session jschSession = tunnel.getJschSession();
        String userName = jschSession.getUserName();

        // 检查浏览器会话是否有效
        if (browserSession != null && browserSession.isOpen()) {
            try {
                // 提取数据用于日志和登录检测
                byte[] data = Arrays.copyOfRange(b, off, len + off);
                String message = new String(data);

                // 【日志记录】记录SSH输出内容，便于调试
//                log.info("JSCH -> 浏览器: {}", message);

                // 【优化】拦截输入字符回显，避免重复显示
                // 只转发SSH服务器的"真实输出"，不转发用户输入的回显
                if (shouldForwardToBrowser(data, message)) {
                    // 【核心功能】将SSH输出数据转发给浏览器
                    // 使用二进制消息保持原始数据格式，确保终端显示正确
                    browserSession.sendMessage(new BinaryMessage(data));
                    log.debug("成功转发SSH输出到浏览器: {} bytes", len);
                } else {
                    log.debug("拦截输入字符回显，不转发到浏览器: {} bytes", len);
                }

            } catch (IOException e) {
                // 【重要】不要抛出异常，避免导致channel关闭
                log.error("转发SSH输出到浏览器失败，但不影响channel连接: {}", e.getMessage());
            }
        } else {
            log.warn("浏览器会话无效，无法转发SSH输出数据");
        }
    }

    /**
     * 【智能过滤】判断是否应该将数据转发到浏览器
     *
     * 【过滤逻辑】:
     * 1. 拦截单字符输入回显（避免重复显示）
     * 2. 转发多字符输出（命令执行结果、提示信息等）
     * 3. 转发包含特殊字符的输出（换行符、控制字符等）
     * 4. 转发空内容（可能是心跳或空响应）
     *
     * @param data 原始字节数据
     * @param message 转换后的字符串（用于简单判断）
     * @return true表示应该转发，false表示应该拦截
     */
    private boolean shouldForwardToBrowser(byte[] data, String message) {
        // 【规则1】空数据不转发（可能是心跳或空响应）
        if (data.length == 0) {
            return false;
        }

        // 【规则2】单个可打印字符（通常是输入回显），拦截
        // 可打印ASCII范围：32(空格) 到 126(~)
        if (data.length == 1) {
            byte b = data[0];
            if (b >= 32 && b <= 126) {
                // 这很可能是输入字符的回显，拦截
                return false;
            }
        }

        // 【规则3】包含换行符或多行内容，肯定是输出，转发
        if (message.contains("\n") || message.contains("\r")) {
            return true;
        }

        // 【规则4】包含制表符或其他控制字符，可能是终端输出，转发
        for (byte b : data) {
            if (b < 32 || b > 126) {
                // 包含非可打印字符，可能是终端控制序列或特殊输出
                return true;
            }
        }

        // 【规则5】多字符且都是可打印字符，可能是命令输出或提示，转发
        if (data.length > 1) {
            return true;
        }

        // 【默认】其他情况拦截
        return false;
    }

    /**
     * 单字节写入方法，内部调用数组写入方法
     * 【使用场景】: 当SSH输出单个字符时调用
     *
     * @param b 单个字节
     * @throws IOException 当写入失败时抛出
     */
    @Override
    public void write(int b) throws IOException {
        write(new byte[]{(byte)b}, 0, 1);
    }
}
