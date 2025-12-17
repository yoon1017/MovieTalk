package com.movietalk.service;

import com.movietalk.dto.ChatMessage;
import com.movietalk.dto.MovieResponse;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class ChatSessionService {

    // 세션별 대화 기록
    private final Map<String, List<ChatMessage>> sessions = new ConcurrentHashMap<>();

    // 세션별 추천한 영화 ID 목록
    private final Map<String, Set<Integer>> recommendedMovies = new ConcurrentHashMap<>();

    // 세션별 추천 카운트
    private final Map<String, Integer> recommendationCount = new ConcurrentHashMap<>();

    // ⭐ 추가: 세션별 현재 대화 중인 영화
    private final Map<String, MovieResponse> currentMovies = new ConcurrentHashMap<>();

    // 세션 생성
    public String createSession() {
        String sessionId = UUID.randomUUID().toString();
        sessions.put(sessionId, new ArrayList<>());
        recommendedMovies.put(sessionId, new HashSet<>());
        recommendationCount.put(sessionId, 0);
        return sessionId;
    }

    // 메시지 추가
    public void addMessage(String sessionId, ChatMessage message) {
        sessions.computeIfAbsent(sessionId, k -> new ArrayList<>()).add(message);

        // 영화 추천 시 추천 목록에 추가
        if (message.getMovie() != null) {
            recommendedMovies.computeIfAbsent(sessionId, k -> new HashSet<>())
                    .add(message.getMovie().getId());
        }
    }

    // 대화 기록 조회
    public List<ChatMessage> getHistory(String sessionId) {
        return sessions.getOrDefault(sessionId, new ArrayList<>());
    }

    // 마지막 추천 영화 조회
    public MovieResponse getLastRecommendedMovie(String sessionId) {
        List<ChatMessage> history = getHistory(sessionId);
        for (int i = history.size() - 1; i >= 0; i--) {
            if ("assistant".equals(history.get(i).getRole()) && history.get(i).getMovie() != null) {
                return history.get(i).getMovie();
            }
        }
        return null;
    }

    // 추천한 영화 ID 목록 조회
    public Set<Integer> getRecommendedMovieIds(String sessionId) {
        return recommendedMovies.getOrDefault(sessionId, new HashSet<>());
    }

    // 추천 횟수 증가 및 조회
    public int incrementAndGetCount(String sessionId) {
        int count = recommendationCount.getOrDefault(sessionId, 0) + 1;
        recommendationCount.put(sessionId, count);
        return count;
    }

    // 세션 삭제
    public void deleteSession(String sessionId) {
        sessions.remove(sessionId);
        recommendedMovies.remove(sessionId);
        recommendationCount.remove(sessionId);
        currentMovies.remove(sessionId); // ⭐ 추가
    }

    // 추천 카운트 리셋 (새로운 검색 조건일 때)
    public void resetRecommendationCount(String sessionId) {
        recommendationCount.put(sessionId, 0);
        recommendedMovies.put(sessionId, new HashSet<>());
        currentMovies.remove(sessionId); // ⭐ 추가: 새 검색 시 현재 영화도 초기화
        System.out.println("=== 추천 카운트 및 이력 리셋 ===");
    }

    // ========== ⭐ 현재 대화 중인 영화 관리 메서드 ==========

    /**
     * 현재 대화 중인 영화 설정
     */
    public void setCurrentDiscussingMovie(String sessionId, MovieResponse movie) {
        if (!sessions.containsKey(sessionId)) {
            throw new RuntimeException("세션을 찾을 수 없습니다: " + sessionId);
        }
        currentMovies.put(sessionId, movie);
        System.out.println("→ 현재 대화 영화 설정: " + movie.getTitle());
    }

    /**
     * 현재 대화 중인 영화 조회
     */
    public MovieResponse getCurrentDiscussingMovie(String sessionId) {
        return currentMovies.get(sessionId);
    }

    /**
     * 현재 대화 중인 영화 초기화
     */
    public void clearCurrentDiscussingMovie(String sessionId) {
        currentMovies.remove(sessionId);
        System.out.println("→ 현재 대화 영화 초기화");
    }
}