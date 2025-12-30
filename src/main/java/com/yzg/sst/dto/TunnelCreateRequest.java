package com.yzg.sst.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 创建隧道请求参数
 * @author yzg
 */
@Data
public class TunnelCreateRequest {

    /**
     * 产品Key
     */
    @NotBlank(message = "productKey不能为空")
    private String productKey;

    /**
     * 设备名称
     */
    @NotBlank(message = "deviceName不能为空")
    private String deviceName;

}
