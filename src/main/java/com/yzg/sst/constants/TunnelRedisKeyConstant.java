package com.yzg.sst.constants;

/**
 * WebSocket隧道服务Redis Key常量
 * @author yzg
 */
public class TunnelRedisKeyConstant {

    /**
     * 隧道元数据 tunnel:session:{tunnelId}
     * 存储TunnelSession对象，TTL=token过期时间
     */
    public static final String TUNNEL_SESSION = "tunnel:session:%s";

    /**
     * 设备隧道映射 tunnel:device:{productKey}:{deviceName} -> tunnelId
     * TTL=token过期时间
     */
    public static final String TUNNEL_DEVICE_MAPPING = "tunnel:device:%s:%s";

    /**
     * Token到隧道ID映射 tunnel:token:{token} -> tunnelId
     * TTL=token过期时间
     */
    public static final String TUNNEL_TOKEN_MAPPING = "tunnel:token:%s";

    /**
     * 设备连接状态 tunnel:device:connected:{tunnelId} -> sessionId
     * TTL跟随隧道过期时间
     */
    public static final String TUNNEL_DEVICE_CONNECTED = "tunnel:device:connected:%s";

    /**
     * 浏览器连接状态 tunnel:browser:connected:{tunnelId} -> sessionId
     * TTL由浏览器活跃时间续期
     */
    public static final String TUNNEL_BROWSER_CONNECTED = "tunnel:browser:connected:%s";

    /**
     * SessionId到TunnelId映射（设备端）tunnel:session:device:{sessionId} -> tunnelId
     */
    public static final String TUNNEL_SESSION_DEVICE = "tunnel:session:device:%s";

    /**
     * SessionId到TunnelId映射（浏览器端）tunnel:session:browser:{sessionId} -> tunnelId
     */
    public static final String TUNNEL_SESSION_BROWSER = "tunnel:session:browser:%s";

    /**
     * 隧道会话ID计数器 tunnel:session:id:{tunnelId} -> counter
     * 原子递增计数器，从1000开始
     */
    public static final String TUNNEL_SESSION_ID_COUNTER = "tunnel:session:id:%s";

    private TunnelRedisKeyConstant() {}
}
