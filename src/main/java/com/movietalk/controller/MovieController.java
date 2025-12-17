package com.movietalk.controller;

import com.movietalk.dto.*;
import com.movietalk.service.ChatSessionService;
import com.movietalk.service.MovieRecommendationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/movie")
@CrossOrigin(origins = "*")
public class MovieController {

    @Autowired
    private MovieRecommendationService recommendationService;

    @Autowired
    private ChatSessionService chatSessionService;

    @GetMapping("/test")
    public String test() {
        return "MovieTalk API is working!";
    }

    // 기존 단순 추천 API (V1.5)
    @PostMapping("/recommend")
    public ResponseEntity<?> recommendMovie(@RequestBody MovieRequest request) {
        try {
            String userQuery = request.getQuery();

            if (userQuery == null || userQuery.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("검색어를 입력해주세요.");
            }

            MovieResponse response = recommendationService.recommendMovie(userQuery);
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body("추천 중 오류 발생: " + e.getMessage());
        }
    }

    // 세션 시작 (V2.0)
    @PostMapping("/session/start")
    public ResponseEntity<Map<String, String>> startSession() {
        String sessionId = chatSessionService.createSession();
        System.out.println("=== 새 세션 생성: " + sessionId + " ===");
        return ResponseEntity.ok(Map.of("sessionId", sessionId));
    }

    // 대화형 추천 (V2.0 + V3.0 개선)
    @PostMapping("/chat")
    public ResponseEntity<?> chat(@RequestBody ChatRequest request) {
        try {
            String sessionId = request.getSessionId();
            String userMessage = request.getMessage();

            if (sessionId == null || sessionId.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("sessionId가 필요합니다.");
            }

            if (userMessage == null || userMessage.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("메시지를 입력해주세요.");
            }

            System.out.println("=== 채팅 요청 ===");
            System.out.println("세션 ID: " + sessionId);
            System.out.println("사용자 메시지: " + userMessage);

            // 대화 기록 조회
            List<ChatMessage> history = chatSessionService.getHistory(sessionId);
            System.out.println("이전 대화 수: " + history.size());

            // ⭐ 핵심 개선: 현재 대화 중인 영화 확인
            MovieResponse currentMovie = chatSessionService.getCurrentDiscussingMovie(sessionId);

            // 1️⃣ 현재 영화에 대한 대화인지 판단
            if (currentMovie != null && isDiscussingCurrentMovie(userMessage, currentMovie)) {
                System.out.println("→ 현재 영화(" + currentMovie.getTitle() + ")에 대한 토론 계속");

                // 사용자 메시지 저장
                chatSessionService.addMessage(sessionId,
                        new ChatMessage("user", userMessage, null));

                // 영화 토론 진행
                String answer = recommendationService.discussMovie(currentMovie.getTitle(), userMessage);

                // AI 응답 저장
                chatSessionService.addMessage(sessionId,
                        new ChatMessage("assistant", answer, null));

                // 토론 응답 반환
                return ResponseEntity.ok(Map.of(
                        "type", "discussion",
                        "movieTitle", currentMovie.getTitle(),
                        "answer", answer
                ));
            }

            // 2️⃣ 새로운 추천 요청
            System.out.println("→ 새로운 영화 추천 요청");

            // 사용자 메시지 저장
            chatSessionService.addMessage(sessionId,
                    new ChatMessage("user", userMessage, null));

            // 영화 추천 (대화 맥락 포함 + 랜덤 선택)
            MovieResponse movie = recommendationService.recommendMovieWithContext(
                    userMessage, history, sessionId, chatSessionService);

            // ⭐ 추천된 영화를 현재 대화 중인 영화로 설정
            chatSessionService.setCurrentDiscussingMovie(sessionId, movie);

            // AI 응답 저장
            chatSessionService.addMessage(sessionId,
                    new ChatMessage("assistant", movie.getRecommendationReason(), movie));

            System.out.println("=== 추천 완료: " + movie.getTitle() + " ===");

            return ResponseEntity.ok(movie);

        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body("오류: " + e.getMessage());
        }
    }

    /**
     * 현재 영화에 대한 대화인지 판단하는 메서드
     */
    private boolean isDiscussingCurrentMovie(String userMessage, MovieResponse currentMovie) {
        String lowerMsg = userMessage.toLowerCase().trim();

        // 🚫 명확한 새 추천 요청 키워드
        String[] newRequestKeywords = {
                "추천", "다른", "또", "다음", "새로운", "바꿔",
                "다시", "다른 영화", "다른거", "다른 거"
        };

        for (String keyword : newRequestKeywords) {
            if (lowerMsg.contains(keyword)) {
                return false; // 새 추천 요청
            }
        }

        // ✅ 현재 영화에 대한 대화 키워드
        String[] discussionKeywords = {
                "왜", "어떻게", "어떤", "누가", "무엇", "언제",
                "씬", "장면", "배우", "연출", "스토리", "결말",
                "초반", "중반", "후반", "마지막", "처음", "끝",
                "너무", "좀", "진짜", "엄청", "되게", "완전",
                "그런데", "근데", "그치만", "하지만", "그래도",
                "평가", "리뷰", "반응", "평점", "비판"
        };

        for (String keyword : discussionKeywords) {
            if (lowerMsg.contains(keyword)) {
                return true; // 현재 영화 토론
            }
        }

        // 짧은 메시지는 대부분 현재 영화에 대한 반응
        if (userMessage.length() < 15) {
            return true;
        }

        // 기본값: 현재 영화에 대한 대화로 간주
        return true;
    }

    // 영화에 대한 질문/토론 (V3.0 - 기존 유지)
    @PostMapping("/ask-about-movie")
    public ResponseEntity<?> askAboutMovie(@RequestBody Map<String, Object> request) {
        try {
            String sessionId = (String) request.get("sessionId");
            String movieTitle = (String) request.get("movieTitle");
            String question = (String) request.get("question");

            if (sessionId == null || movieTitle == null || question == null) {
                return ResponseEntity.badRequest().body("sessionId, movieTitle, question 필요");
            }

            System.out.println("=== 영화 토론 요청 ===");
            System.out.println("영화: " + movieTitle);
            System.out.println("질문: " + question);

            // 영화 검색 및 토론
            String answer = recommendationService.discussMovie(movieTitle, question);

            // 대화 기록 저장
            chatSessionService.addMessage(sessionId,
                    new ChatMessage("user", question, null));
            chatSessionService.addMessage(sessionId,
                    new ChatMessage("assistant", answer, null));

            return ResponseEntity.ok(Map.of("answer", answer));

        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body("오류: " + e.getMessage());
        }
    }

    // 대화 기록 조회 (디버그용)
    @GetMapping("/session/{sessionId}/history")
    public ResponseEntity<?> getHistory(@PathVariable String sessionId) {
        List<ChatMessage> history = chatSessionService.getHistory(sessionId);
        return ResponseEntity.ok(history);
    }
}