package com.yzg.sst.dto;

import lombok.Data;

/**
 * 通道dto - 下发给设备的隧道连接信息
 * 示例:
 * {
 *   "schema":"wss",
 *   "path":"/tunnel/e0dfc3fc-b07a-44b6-a018-d472c2156659/dest",
 *   "token_expire":604799,
 *   "tunnel_id":"e0dfc3fc-b07a-44b6-a018-d472c2156659",
 *   "payload_mode":"app-proxy",
 *   "port":443,
 *   "host":"iot-secure-tunnel-cn-sh.aliyuncs.com",
 *   "operation":"connect",
 *   "uri":"wss://iot-secure-tunnel-cn-sh.aliyuncs.com/tunnel/e0dfc3fc-b07a-44b6-a018-d472c2156659/dest",
 *   "token":"6229b5a8-dc94-4934-acdb-e6202864d20f"
 * }
 *
 * 连接路径说明:
 * - 设备端: /tunnel/{tunnel_id}/dest (需要token验证)
 * - 浏览器端: /tunnel/{tunnel_id}/source (只验证tunnel存在且设备已连接)
 */
@Data
public class TunnelDto {

    /**
     * websocket协议 ws/wss
     */
    private String schema;

    /**
     * 设备端通道路径 /tunnel/{tunnel_id}/dest
     */
    private String path;

    /**
     * token过期时间（秒）
     */
    private Integer token_expire;

    /**
     * 隧道ID
     */
    private String tunnel_id;

    /**
     * 传输模式
     */
    private String payload_mode;

    /**
     * 端口
     */
    private Integer port;

    /**
     * 主机
     */
    private String host;

    /**
     * 操作类型
     */
    private String operation;

    /**
     * 设备端完整连接uri
     */
    private String uri;

    /**
     * 设备端连接token
     */
    private String token;

    /**
     * 浏览器端连接路径 /tunnel/{tunnel_id}/source
     */
    private String source_path;

    /**
     * 浏览器端完整连接uri
     */
    private String source_uri;

}
