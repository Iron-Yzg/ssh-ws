package com.yzg.sst.util;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yzg.sst.dto.AliyunSshFrame;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public final class SdkFrame {

    private static final ObjectMapper objectMapper = new ObjectMapper();

    public static byte[] wrap(String sessionId, long frameId, int frameType, byte[] ssh) {
        // .T{"frame_id":...,"frame_type":4,...} + ssh

        AliyunSshFrame header = AliyunSshFrame.builder()
                .frameId(frameId)
                .frameType(frameType)
                .serviceType("_SSH")
                .sessionId(sessionId)
                .build();
        byte[] headerBytes = null;
        try {
            headerBytes = objectMapper.writeValueAsBytes(header);
        } catch (JsonProcessingException e) {
            throw new RuntimeException(e);
        }

        // 组装完整消息
        ByteBuffer buffer = ByteBuffer.allocate(2 + headerBytes.length + (ssh != null ? ssh.length : 0));
        buffer.order(ByteOrder.BIG_ENDIAN);
        buffer.putShort((short) headerBytes.length);
        buffer.put(headerBytes);
        if (ssh != null) {
            buffer.put(ssh);
        }
        return buffer.array();
    }

    public static int getFrameType(int msgType) {
        int frameType = 0;
        switch (msgType) {
            case 1 -> frameType = 1;
            case 2 -> frameType = 2;
            case 3 -> frameType = 3;
            case 4, 7, 22, 256 -> frameType = 4;
        }
        return frameType;
    }
}

