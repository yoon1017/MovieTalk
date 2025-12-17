package com.movietalk.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.*;

@Service
public class TmdbService {

    @Value("${tmdb.api.key}")
    private String apiKey;

    private final String baseUrl = "https://api.themoviedb.org/3";
    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    // Getter 추가 (다른 서비스에서 사용)
    public String getApiKey() {
        return apiKey;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    // 장르 이름 → ID 변환
    public List<Integer> convertGenreNamesToIds(List<String> genreNames) throws Exception {
        String url = baseUrl + "/genre/movie/list?api_key=" + apiKey + "&language=ko-KR";
        String response = restTemplate.getForObject(url, String.class);
        JsonNode genres = objectMapper.readTree(response).get("genres");

        List<Integer> genreIds = new ArrayList<>();
        for (String genreName : genreNames) {
            for (JsonNode genre : genres) {
                if (genre.get("name").asText().equalsIgnoreCase(genreName)) {
                    genreIds.add(genre.get("id").asInt());
                    break;
                }
            }
        }
        return genreIds;
    }

    // 장르 ID → 이름 변환
    public List<String> convertGenreIdsToNames(List<Integer> genreIds) throws Exception {
        String url = baseUrl + "/genre/movie/list?api_key=" + apiKey + "&language=ko-KR";
        String response = restTemplate.getForObject(url, String.class);
        JsonNode genres = objectMapper.readTree(response).get("genres");

        List<String> genreNames = new ArrayList<>();
        for (Integer genreId : genreIds) {
            for (JsonNode genre : genres) {
                if (genre.get("id").asInt() == genreId) {
                    genreNames.add(genre.get("name").asText());
                    break;
                }
            }
        }
        return genreNames;
    }

    // 키워드 이름 → ID 변환
    public List<Integer> convertKeywordNamesToIds(List<String> keywordNames) throws Exception {
        List<Integer> keywordIds = new ArrayList<>();

        for (String keywordName : keywordNames) {
            String url = baseUrl + "/search/keyword?api_key=" + apiKey + "&query=" + keywordName;
            String response = restTemplate.getForObject(url, String.class);
            JsonNode results = objectMapper.readTree(response).get("results");

            if (results.size() > 0) {
                keywordIds.add(results.get(0).get("id").asInt());
            }
        }
        return keywordIds;
    }

    // 영화 검색 (Discover API)
    public JsonNode discoverMovies(List<Integer> genreIds, List<Integer> keywordIds) throws Exception {
        StringBuilder urlBuilder = new StringBuilder(baseUrl + "/discover/movie?api_key=" + apiKey);
        urlBuilder.append("&language=ko-KR");
        urlBuilder.append("&sort_by=popularity.desc");
        urlBuilder.append("&page=1");
        urlBuilder.append("&vote_average.gte=5");
        urlBuilder.append("&vote_count.gte=50");

        // 장르: 명확한 장르 1개만 사용
        if (!genreIds.isEmpty()) {
            // 첫 번째 장르만 사용
            urlBuilder.append("&with_genres=").append(genreIds.get(0));
            System.out.println("장르 필터링: " + genreIds.get(0) + "만 사용 (나머지 무시)");
        }

        // 키워드: 1개만 사용 (더 넓은 결과)
        if (!keywordIds.isEmpty()) {
            urlBuilder.append("&with_keywords=").append(keywordIds.get(0));
            System.out.println("키워드 필터링: " + keywordIds.get(0) + "만 사용");
        }

        String url = urlBuilder.toString();
        System.out.println("=== TMDB 요청 URL ===");
        System.out.println(url);

        String response = restTemplate.getForObject(url, String.class);
        return objectMapper.readTree(response).get("results");
    }

    // 영화 상세 정보 조회
    public JsonNode getMovieDetails(int movieId) throws Exception {
        String url = baseUrl + "/movie/" + movieId + "?api_key=" + apiKey + "&language=ko-KR";
        String response = restTemplate.getForObject(url, String.class);
        return objectMapper.readTree(response);
    }

    // 영화 키워드 조회
    public List<String> getMovieKeywords(int movieId) throws Exception {
        String url = baseUrl + "/movie/" + movieId + "/keywords?api_key=" + apiKey;
        String response = restTemplate.getForObject(url, String.class);
        JsonNode keywords = objectMapper.readTree(response).get("keywords");

        List<String> keywordList = new ArrayList<>();
        for (JsonNode keyword : keywords) {
            keywordList.add(keyword.get("name").asText());
        }
        return keywordList;
    }

    // OTT 제공 정보 조회 (구독 + 대여 + 구매 통합)
    public JsonNode getOttProviders(int movieId) throws Exception {
        String url = baseUrl + "/movie/" + movieId + "/watch/providers?api_key=" + apiKey;
        String response = restTemplate.getForObject(url, String.class);
        JsonNode root = objectMapper.readTree(response);

        JsonNode krData = root.path("results").path("KR");

        // 모든 제공 방식 통합
        List<JsonNode> allProviders = new ArrayList<>();
        Set<Integer> addedIds = new HashSet<>();  // 중복 제거용

        // 1. flatrate (구독)
        if (!krData.path("flatrate").isMissingNode()) {
            for (JsonNode provider : krData.path("flatrate")) {
                int providerId = provider.get("provider_id").asInt();
                if (!addedIds.contains(providerId)) {
                    allProviders.add(provider);
                    addedIds.add(providerId);
                }
            }
            System.out.println("→ 구독 서비스: " + allProviders.size() + "개");
        }

        // 2. rent (대여)
        if (!krData.path("rent").isMissingNode()) {
            for (JsonNode provider : krData.path("rent")) {
                int providerId = provider.get("provider_id").asInt();
                if (!addedIds.contains(providerId)) {
                    allProviders.add(provider);
                    addedIds.add(providerId);
                }
            }
            System.out.println("→ 대여 서비스: " + addedIds.size() + "개 (누적)");
        }

        // 3. buy (구매)
        if (!krData.path("buy").isMissingNode()) {
            for (JsonNode provider : krData.path("buy")) {
                int providerId = provider.get("provider_id").asInt();
                if (!addedIds.contains(providerId)) {
                    allProviders.add(provider);
                    addedIds.add(providerId);
                }
            }
            System.out.println("→ 구매 서비스: " + addedIds.size() + "개 (누적)");
        }

        if (allProviders.isEmpty()) {
            System.out.println("→ 한국 OTT 정보 없음");
        }

        // JsonNode 배열로 변환
        com.fasterxml.jackson.databind.node.ArrayNode resultArray = objectMapper.createArrayNode();
        for (JsonNode provider : allProviders) {
            resultArray.add(provider);
        }

        return resultArray;
    }

    // ===== V3.0: 리뷰 수집 메서드 =====

    // 인기 영화 목록 가져오기
    public List<JsonNode> getPopularMovies(int count) throws Exception {
        List<JsonNode> allMovies = new ArrayList<>();
        int pages = Math.min((count / 20) + 1, 5);

        for (int page = 1; page <= pages; page++) {
            String url = baseUrl + "/movie/popular?api_key=" + apiKey +
                    "&language=ko-KR&page=" + page;
            String response = restTemplate.getForObject(url, String.class);
            JsonNode results = objectMapper.readTree(response).get("results");

            for (JsonNode movie : results) {
                allMovies.add(movie);
                if (allMovies.size() >= count) break;
            }
            if (allMovies.size() >= count) break;

            Thread.sleep(300);
        }

        System.out.println("=== 인기 영화 " + allMovies.size() + "개 조회 완료 ===");
        return allMovies;
    }

    // 평점 높은 영화 가져오기 (Top Rated)
    public List<JsonNode> getTopRatedMovies(int count) throws Exception {
        List<JsonNode> allMovies = new ArrayList<>();
        int pages = Math.min((count / 20) + 1, 5);

        for (int page = 1; page <= pages; page++) {
            String url = baseUrl + "/movie/top_rated?api_key=" + apiKey +
                    "&language=ko-KR&page=" + page;
            String response = restTemplate.getForObject(url, String.class);
            JsonNode results = objectMapper.readTree(response).get("results");

            for (JsonNode movie : results) {
                allMovies.add(movie);
                if (allMovies.size() >= count) break;
            }
            if (allMovies.size() >= count) break;

            Thread.sleep(300);
        }

        System.out.println("=== Top Rated 영화 " + allMovies.size() + "개 조회 완료 ===");
        return allMovies;
    }

    // 리뷰 텍스트만 가져오기 (요약용)
    public List<String> getMovieReviewTexts(int movieId, int maxReviews) throws Exception {
        String url = baseUrl + "/movie/" + movieId + "/reviews?api_key=" + apiKey + "&language=en-US&page=1";

        try {
            String response = restTemplate.getForObject(url, String.class);
            JsonNode results = objectMapper.readTree(response).get("results");

            List<String> reviews = new ArrayList<>();
            for (JsonNode review : results) {
                String content = review.get("content").asText();
                if (content.length() > 1000) {
                    content = content.substring(0, 1000) + "...";
                }
                reviews.add(content);
                if (reviews.size() >= maxReviews) break;
            }
            return reviews;

        } catch (Exception e) {
            System.out.println("리뷰 가져오기 실패: " + movieId);
            return new ArrayList<>();
        }
    }

    // 리뷰 상세 정보 가져오기 (DB 저장용)
    public List<Map<String, Object>> getMovieReviewsDetailed(int movieId, int maxReviews) throws Exception {
        String url = baseUrl + "/movie/" + movieId + "/reviews?api_key=" + apiKey + "&language=en-US&page=1";

        try {
            String response = restTemplate.getForObject(url, String.class);
            JsonNode results = objectMapper.readTree(response).get("results");

            List<Map<String, Object>> reviews = new ArrayList<>();
            for (JsonNode review : results) {
                Map<String, Object> reviewData = new HashMap<>();

                // 작성자
                String author = review.path("author").asText();
                reviewData.put("author", author);

                // 평점 (author_details.rating)
                double rating = review.path("author_details").path("rating").asDouble(0.0);
                reviewData.put("rating", rating);

                // 리뷰 내용 (전체)
                String content = review.get("content").asText();
                reviewData.put("reviewText", content);

                reviews.add(reviewData);
                if (reviews.size() >= maxReviews) break;
            }
            return reviews;

        } catch (Exception e) {
            System.out.println("리뷰 상세 정보 가져오기 실패: " + movieId);
            return new ArrayList<>();
        }
    }
}