package com.yzg.sst.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * SDK消息格式
 * 用于设备端SDK通信的标准消息格式
 * @author yzg
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AliyunSshFrame {

    @JsonProperty("frame_id")
    private long frameId;

    @JsonProperty("frame_type")
    private int frameType;

    @JsonProperty("service_type")
    private String serviceType = "_SSH";

    @JsonProperty("session_id")
    private String sessionId;
}