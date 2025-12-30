package com.yzg.sst.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 隧道元数据，存储在Redis中
 * 注意：连接状态和过期时间通过Redis的独立Key管理，不存储在此对象中
 * @author yzg
 */
@Data
public class TunnelSession implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 隧道ID
     */
    private String tunnelId;

    /**
     * 产品Key
     */
    private String productKey;

    /**
     * 设备名称
     */
    private String deviceName;

    /**
     * 隧道token
     */
    private String token;

    /**
     * 创建时间戳
     */
    private Long createTime;

    /**
     * Token过期时间（秒）- 用于返回给客户端
     */
    private Integer tokenExpireSeconds;

}
