package com.movietalk.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.movietalk.dto.MovieResponse;
import com.movietalk.dto.OttProvider;
import com.movietalk.entity.MovieReview;
import com.movietalk.entity.ReviewSummary;
import com.movietalk.repository.MovieReviewRepository;
import com.movietalk.repository.ReviewSummaryRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.*;

@Service
public class MovieRecommendationService {

    @Autowired
    private TmdbService tmdbService;

    @Autowired
    private GeminiService geminiService;

    @Autowired
    private ReviewSummaryRepository reviewSummaryRepository;

    @Autowired
    private MovieReviewRepository movieReviewRepository;

    // 기존 단순 추천 (V1.5)
    public MovieResponse recommendMovie(String userQuery) throws Exception {
        // 1단계: AI가 장르/키워드 추출
        Map<String, Object> criteria = geminiService.extractCriteria(userQuery);
        System.out.println("=== AI 분석 결과 ===");
        System.out.println("장르: " + criteria.get("genres"));
        System.out.println("키워드: " + criteria.get("keywords"));

        List<String> genreNames = (List<String>) criteria.get("genres");
        List<String> keywordNames = (List<String>) criteria.get("keywords");

        // 2단계: 장르 ID 변환
        List<Integer> genreIds = tmdbService.convertGenreNamesToIds(genreNames);
        System.out.println("장르 ID: " + genreIds);

        // 3단계: 키워드 ID 변환
        List<Integer> keywordIds = tmdbService.convertKeywordNamesToIds(keywordNames);
        System.out.println("키워드 ID: " + keywordIds);

        // 4단계: TMDB에서 후보군 검색
        JsonNode candidates = tmdbService.discoverMovies(genreIds, keywordIds);

        if (candidates.size() == 0) {
            throw new RuntimeException("조건에 맞는 영화를 찾지 못했습니다.");
        }

        // 5단계: AI가 최종 영화 선택
        Map<String, Object> selection = geminiService.selectBestMovie(userQuery, candidates);
        int chosenMovieId = (int) selection.get("chosenMovieId");
        String reason = (String) selection.get("recommendationReason");

        // 선택된 영화 정보 찾기
        for (JsonNode movie : candidates) {
            if (movie.get("id").asInt() == chosenMovieId) {

                // 영화 상세 정보 조회 (장르)
                JsonNode details = tmdbService.getMovieDetails(chosenMovieId);
                List<Integer> genreIds2 = new ArrayList<>();
                for (JsonNode genre : details.get("genres")) {
                    genreIds2.add(genre.get("id").asInt());
                }
                List<String> genreNamesResult = tmdbService.convertGenreIdsToNames(genreIds2);

                // 키워드 조회
                List<String> movieKeywords = tmdbService.getMovieKeywords(chosenMovieId);
                List<String> limitedKeywords = movieKeywords.subList(0, Math.min(5, movieKeywords.size()));

                // OTT 정보 조회
                JsonNode ottProvidersJson = tmdbService.getOttProviders(chosenMovieId);
                List<OttProvider> ottProviders = new ArrayList<>();
                for (JsonNode provider : ottProvidersJson) {
                    ottProviders.add(new OttProvider(
                            provider.get("provider_name").asText(),
                            provider.get("logo_path").asText()
                    ));
                }
                System.out.println("=== OTT 제공: " + ottProviders.size() + "개 ===");

                return new MovieResponse(
                        chosenMovieId,
                        movie.get("title").asText(),
                        movie.get("overview").asText(),
                        movie.get("poster_path").asText(),
                        reason,
                        genreNamesResult,
                        limitedKeywords,
                        movie.get("vote_average").asDouble(),
                        ottProviders
                );
            }
        }

        throw new RuntimeException("영화 선택 실패");
    }

    // 대화 맥락을 고려한 추천 (V2.0)
    public MovieResponse recommendMovieWithContext(
            String userQuery,
            List<com.movietalk.dto.ChatMessage> history,
            String sessionId,
            ChatSessionService chatSessionService) throws Exception {

        // 1단계: AI가 대화 맥락 포함해서 장르/키워드 추출
        Map<String, Object> criteria = geminiService.extractCriteriaWithContext(userQuery, history);
        System.out.println("=== AI 분석 결과 (맥락 포함) ===");
        System.out.println("장르: " + criteria.get("genres"));
        System.out.println("키워드: " + criteria.get("keywords"));

        List<String> genreNames = (List<String>) criteria.get("genres");
        List<String> keywordNames = (List<String>) criteria.get("keywords");

        // 장르/키워드 변경 감지
        boolean criteriaChanged = false;
        if (history.size() > 0) {
            MovieResponse lastMovie = chatSessionService.getLastRecommendedMovie(sessionId);
            if (lastMovie != null) {
                List<String> lastGenres = lastMovie.getGenres();
                if (!genreNames.containsAll(lastGenres) || !lastGenres.containsAll(genreNames)) {
                    criteriaChanged = true;
                    System.out.println("=== 검색 조건 변경 감지 ===");
                }
            }
        }

        // 조건이 변경되면 카운트 리셋
        if (criteriaChanged) {
            chatSessionService.resetRecommendationCount(sessionId);
        }

        // 2~4단계: TMDB 검색
        List<Integer> genreIds = tmdbService.convertGenreNamesToIds(genreNames);
        System.out.println("장르 ID: " + genreIds);

        List<Integer> keywordIds = tmdbService.convertKeywordNamesToIds(keywordNames);
        System.out.println("키워드 ID: " + keywordIds);

        JsonNode candidates = tmdbService.discoverMovies(genreIds, keywordIds);

        if (candidates.size() == 0) {
            throw new RuntimeException("조건에 맞는 영화를 찾지 못했습니다.");
        }

        System.out.println("=== 후보 영화 수: " + candidates.size() + " ===");

        // 5단계: 랜덤 선택 로직
        int recommendCount = chatSessionService.incrementAndGetCount(sessionId);
        Set<Integer> alreadyRecommended = chatSessionService.getRecommendedMovieIds(sessionId);

        // 범위 계산 개선
        int totalCandidates = candidates.size();
        int rangeSize = Math.min(5, totalCandidates);
        int rangeStart = Math.min((recommendCount - 1) * rangeSize, totalCandidates - 1);
        int rangeEnd = Math.min(rangeStart + rangeSize, totalCandidates);

        System.out.println("=== 추천 횟수: " + recommendCount + "회 ===");
        System.out.println("=== 검색 범위: " + rangeStart + "~" + (rangeEnd - 1) + " (전체 " + totalCandidates + "개) ===");

        // 범위 내에서 아직 추천 안 한 영화 찾기
        List<JsonNode> availableMovies = new ArrayList<>();
        for (int i = rangeStart; i < rangeEnd; i++) {
            JsonNode movie = candidates.get(i);
            int movieId = movie.get("id").asInt();
            if (!alreadyRecommended.contains(movieId)) {
                availableMovies.add(movie);
            }
        }

        // 범위 내에 추천 안 한 영화 없으면 전체 범위로 확대
        if (availableMovies.isEmpty()) {
            System.out.println("=== 범위 내 미추천 영화 없음, 전체 검색 ===");
            for (int i = 0; i < totalCandidates; i++) {
                JsonNode movie = candidates.get(i);
                int movieId = movie.get("id").asInt();
                if (!alreadyRecommended.contains(movieId)) {
                    availableMovies.add(movie);
                }
            }
        }

        if (availableMovies.isEmpty()) {
            throw new RuntimeException("모든 영화를 이미 추천했습니다. 새로운 조건으로 검색해주세요.");
        }

        // 랜덤 선택
        Random random = new Random();
        JsonNode chosenMovie = availableMovies.get(random.nextInt(availableMovies.size()));
        int chosenMovieId = chosenMovie.get("id").asInt();

        System.out.println("=== 선택된 영화: " + chosenMovie.get("title").asText() + " (ID: " + chosenMovieId + ") ===");

        // AI 추천 이유 생성
        String reason = String.format("'%s' 장르의 인기 영화로, 요청하신 조건에 잘 맞습니다.",
                genreNames.isEmpty() ? "추천" : String.join(", ", genreNames));

        // 영화 상세 정보 조회
        JsonNode details = tmdbService.getMovieDetails(chosenMovieId);
        List<Integer> genreIds2 = new ArrayList<>();
        for (JsonNode genre : details.get("genres")) {
            genreIds2.add(genre.get("id").asInt());
        }
        List<String> genreNamesResult = tmdbService.convertGenreIdsToNames(genreIds2);

        List<String> movieKeywords = tmdbService.getMovieKeywords(chosenMovieId);
        List<String> limitedKeywords = movieKeywords.subList(0, Math.min(5, movieKeywords.size()));

        // OTT 정보 조회
        JsonNode ottProvidersJson = tmdbService.getOttProviders(chosenMovieId);
        List<OttProvider> ottProviders = new ArrayList<>();
        for (JsonNode provider : ottProvidersJson) {
            ottProviders.add(new OttProvider(
                    provider.get("provider_name").asText(),
                    provider.get("logo_path").asText()
            ));
        }
        System.out.println("=== OTT 제공: " + ottProviders.size() + "개 ===");

        return new MovieResponse(
                chosenMovieId,
                chosenMovie.get("title").asText(),
                chosenMovie.get("overview").asText(),
                chosenMovie.get("poster_path").asText(),
                reason,
                genreNamesResult,
                limitedKeywords,
                chosenMovie.get("vote_average").asDouble(),
                ottProviders
        );
    }

    // 영화 토론 (V3.0)
    public String discussMovie(String movieTitle, String question) throws Exception {

        // 1. TMDB에서 영화 검색
        String searchUrl = tmdbService.getBaseUrl() + "/search/movie?api_key=" +
                tmdbService.getApiKey() + "&language=ko-KR&query=" + movieTitle;
        RestTemplate restTemplate = new RestTemplate();
        String response = restTemplate.getForObject(searchUrl, String.class);
        JsonNode results = new ObjectMapper().readTree(response).get("results");

        if (results.size() == 0) {
            return "'" + movieTitle + "' 영화를 찾을 수 없습니다. 정확한 제목을 입력해주세요.";
        }

        int movieId = results.get(0).get("id").asInt();
        String exactTitle = results.get(0).get("title").asText();

        System.out.println("→ 영화 찾음: " + exactTitle + " (ID: " + movieId + ")");

        // 2. 리뷰 요약본 확인
        ReviewSummary summary = reviewSummaryRepository.findByMovieId(movieId);

        if (summary == null) {
            // 리뷰 없음 - Gemini 일반 지식 사용
            System.out.println("→ 리뷰 없음, Gemini 일반 지식 사용");
            return geminiService.answerWithoutReviews(exactTitle, question);
        }

        // 3. 질문 유형 분석
        boolean needsDetailedAnswer = isDetailedQuestion(question);

        if (needsDetailedAnswer) {
            // 상세 질문 - 전체 리뷰 사용
            System.out.println("→ 상세 질문, 전체 리뷰 사용");
            List<MovieReview> allReviews = movieReviewRepository.findByMovieId(movieId);

            if (allReviews.isEmpty()) {
                // 요약은 있는데 원본이 없는 경우
                return geminiService.answerWithSummary(exactTitle, question, summary);
            }

            return geminiService.answerWithAllReviews(exactTitle, question, summary, allReviews);

        } else {
            // 간단 질문 - 요약본만 사용
            System.out.println("→ 간단 질문, 요약본 사용");
            return geminiService.answerWithSummary(exactTitle, question, summary);
        }
    }

    // 상세 질문 판단
    private boolean isDetailedQuestion(String question) {
        String lowerQ = question.toLowerCase();

        // 상세 답변이 필요한 키워드
        String[] detailedKeywords = {
                "왜", "어떻게", "구체적", "자세히", "예를 들어",
                "누가", "어떤 장면", "어느 부분", "무엇 때문에"
        };

        for (String keyword : detailedKeywords) {
            if (lowerQ.contains(keyword)) {
                return true;
            }
        }

        return false;
    }
}