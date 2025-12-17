package com.movietalk.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
public class ChatMessage {
    private String role;           // "user" or "assistant"
    private String content;        // 메시지 내용
    private MovieResponse movie;   // assistant일 때만 (추천 영화)
}