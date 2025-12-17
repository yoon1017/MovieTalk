package com.movietalk.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ChatRequest {
    private String sessionId;      // 세션 ID
    private String message;        // 사용자 메시지
}