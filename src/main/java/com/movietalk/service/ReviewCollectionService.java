package com.movietalk.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.movietalk.entity.MovieReview;
import com.movietalk.entity.ReviewSummary;
import com.movietalk.repository.MovieReviewRepository;
import com.movietalk.repository.ReviewSummaryRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class ReviewCollectionService {

    @Autowired
    private TmdbService tmdbService;

    @Autowired
    private GeminiService geminiService;

    @Autowired
    private ReviewSummaryRepository reviewSummaryRepository;

    @Autowired
    private MovieReviewRepository movieReviewRepository;  // ← 추가

    // Top Rated 영화 리뷰 수집
    public void collectTopRatedMovieReviews(int movieCount) throws Exception {
        System.out.println("=== Top Rated 리뷰 수집 시작: " + movieCount + "개 영화 ===");

        List<JsonNode> movies = tmdbService.getTopRatedMovies(movieCount);

        int successCount = 0;
        int skipCount = 0;
        int failCount = 0;

        for (int i = 0; i < movies.size(); i++) {
            JsonNode movie = movies.get(i);
            int movieId = movie.get("id").asInt();
            String title = movie.get("title").asText();

            System.out.println("\n[" + (i + 1) + "/" + movies.size() + "] " + title);

            try {
                // 이미 수집했는지 확인
                if (reviewSummaryRepository.existsByMovieId(movieId)) {
                    System.out.println("→ 이미 요약본 존재, 스킵");
                    skipCount++;
                    continue;
                }

                // ===== 리뷰 상세 정보 가져오기 (변경!) =====
                List<Map<String, Object>> reviewsDetailed = tmdbService.getMovieReviewsDetailed(movieId, 20);

                if (reviewsDetailed.isEmpty()) {
                    System.out.println("→ 리뷰 없음, 스킵");
                    skipCount++;
                    continue;
                }

                System.out.println("→ 리뷰 " + reviewsDetailed.size() + "개 수집");

                // ===== 1. 원본 리뷰 DB 저장 (NEW!) =====
                for (Map<String, Object> reviewData : reviewsDetailed) {
                    MovieReview reviewEntity = new MovieReview();
                    reviewEntity.setMovieId(movieId);
                    reviewEntity.setAuthor((String) reviewData.get("author"));
                    reviewEntity.setRating((Double) reviewData.get("rating"));
                    reviewEntity.setReviewText((String) reviewData.get("reviewText"));
                    movieReviewRepository.save(reviewEntity);
                }
                System.out.println("→ 원본 리뷰 DB 저장 완료");

                // ===== 2. 요약용 텍스트 추출 =====
                List<String> reviewTexts = reviewsDetailed.stream()
                        .map(r -> {
                            String text = (String) r.get("reviewText");
                            // 요약용은 1000자로 제한
                            return text.length() > 1000 ? text.substring(0, 1000) + "..." : text;
                        })
                        .limit(15)  // 요약은 최대 15개만
                        .toList();

                // ===== 3. Gemini로 요약 =====
                System.out.println("→ AI 요약 중...");
                Map<String, Object> summary = geminiService.summarizeReviews(movieId, title, reviewTexts);

                // ===== 4. 요약본 저장 =====
                ReviewSummary summaryEntity = new ReviewSummary();
                summaryEntity.setMovieId(movieId);
                summaryEntity.setPositiveRatio((Integer) summary.get("positive_ratio"));
                summaryEntity.setTotalReviewsAnalyzed(reviewTexts.size());
                summaryEntity.setEmotionKeywords((String) summary.get("emotion_keywords"));
                summaryEntity.setMood((String) summary.get("mood"));
                summaryEntity.setPraisePoints((String) summary.get("praise_points"));
                summaryEntity.setCriticismPoints((String) summary.get("criticism_points"));
                summaryEntity.setRecommendedCompanion((String) summary.get("recommended_companion"));
                summaryEntity.setRecommendedTime((String) summary.get("recommended_time"));
                summaryEntity.setSummaryText((String) summary.get("summary_text"));

                reviewSummaryRepository.save(summaryEntity);

                System.out.println("✅ 저장 완료!");
                System.out.println("   원본 리뷰: " + reviewsDetailed.size() + "개");
                System.out.println("   긍정 비율: " + summaryEntity.getPositiveRatio() + "%");
                System.out.println("   요약: " + summaryEntity.getSummaryText());

                successCount++;
                Thread.sleep(2000);

            } catch (Exception e) {
                System.out.println("❌ 실패: " + e.getMessage());
                e.printStackTrace();
                failCount++;
            }
        }

        System.out.println("\n=== 수집 완료 ===");
        System.out.println("성공: " + successCount);
        System.out.println("스킵: " + skipCount);
        System.out.println("실패: " + failCount);
    }
    // 인기 영화 리뷰 수집 (Popular)
    public void collectPopularMovieReviews(int movieCount) throws Exception {
        System.out.println("=== 인기 영화 리뷰 수집 시작: " + movieCount + "개 영화 ===");

        List<JsonNode> movies = tmdbService.getPopularMovies(movieCount);

        int successCount = 0;
        int skipCount = 0;
        int failCount = 0;

        for (int i = 0; i < movies.size(); i++) {
            JsonNode movie = movies.get(i);
            int movieId = movie.get("id").asInt();
            String title = movie.get("title").asText();

            System.out.println("\n[" + (i + 1) + "/" + movies.size() + "] " + title);

            try {
                // 이미 수집했는지 확인
                if (reviewSummaryRepository.existsByMovieId(movieId)) {
                    System.out.println("→ 이미 요약본 존재, 스킵");
                    skipCount++;
                    continue;
                }

                // 리뷰 상세 정보 가져오기
                List<Map<String, Object>> reviewsDetailed = tmdbService.getMovieReviewsDetailed(movieId, 20);

                if (reviewsDetailed.isEmpty()) {
                    System.out.println("→ 리뷰 없음, 스킵");
                    skipCount++;
                    continue;
                }

                System.out.println("→ 리뷰 " + reviewsDetailed.size() + "개 수집");

                // 1. 원본 리뷰 DB 저장
                for (Map<String, Object> reviewData : reviewsDetailed) {
                    MovieReview reviewEntity = new MovieReview();
                    reviewEntity.setMovieId(movieId);
                    reviewEntity.setAuthor((String) reviewData.get("author"));
                    reviewEntity.setRating((Double) reviewData.get("rating"));
                    reviewEntity.setReviewText((String) reviewData.get("reviewText"));
                    movieReviewRepository.save(reviewEntity);
                }
                System.out.println("→ 원본 리뷰 DB 저장 완료");

                // 2. 요약용 텍스트 추출
                List<String> reviewTexts = reviewsDetailed.stream()
                        .map(r -> {
                            String text = (String) r.get("reviewText");
                            return text.length() > 1000 ? text.substring(0, 1000) + "..." : text;
                        })
                        .limit(15)
                        .toList();

                // 3. Gemini로 요약
                System.out.println("→ AI 요약 중...");
                Map<String, Object> summary = geminiService.summarizeReviews(movieId, title, reviewTexts);

                // 4. 요약본 저장
                ReviewSummary summaryEntity = new ReviewSummary();
                summaryEntity.setMovieId(movieId);
                summaryEntity.setPositiveRatio((Integer) summary.get("positive_ratio"));
                summaryEntity.setTotalReviewsAnalyzed(reviewTexts.size());
                summaryEntity.setEmotionKeywords((String) summary.get("emotion_keywords"));
                summaryEntity.setMood((String) summary.get("mood"));
                summaryEntity.setPraisePoints((String) summary.get("praise_points"));
                summaryEntity.setCriticismPoints((String) summary.get("criticism_points"));
                summaryEntity.setRecommendedCompanion((String) summary.get("recommended_companion"));
                summaryEntity.setRecommendedTime((String) summary.get("recommended_time"));
                summaryEntity.setSummaryText((String) summary.get("summary_text"));

                reviewSummaryRepository.save(summaryEntity);

                System.out.println("✅ 저장 완료!");
                System.out.println("   원본 리뷰: " + reviewsDetailed.size() + "개");
                System.out.println("   긍정 비율: " + summaryEntity.getPositiveRatio() + "%");
                System.out.println("   요약: " + summaryEntity.getSummaryText());

                successCount++;
                Thread.sleep(2000);

            } catch (Exception e) {
                System.out.println("❌ 실패: " + e.getMessage());
                e.printStackTrace();
                failCount++;
            }
        }

        System.out.println("\n=== 수집 완료 ===");
        System.out.println("성공: " + successCount);
        System.out.println("스킵: " + skipCount);
        System.out.println("실패: " + failCount);
    }
    // 기존 영화의 원본 리뷰 재수집
    public void collectMissingReviews() throws Exception {
        System.out.println("=== 원본 리뷰 누락 영화 검색 시작 ===");

        // 1. 요약본은 있는 모든 영화 ID 가져오기
        List<ReviewSummary> allSummaries = reviewSummaryRepository.findAll();
        System.out.println("요약본 있는 영화: " + allSummaries.size() + "개");

        int successCount = 0;
        int skipCount = 0;
        int failCount = 0;

        for (int i = 0; i < allSummaries.size(); i++) {
            ReviewSummary summary = allSummaries.get(i);
            int movieId = summary.getMovieId();

            try {
                // 2. 이미 원본 리뷰가 있는지 확인
                if (movieReviewRepository.existsByMovieId(movieId)) {
                    skipCount++;
                    continue;
                }

                // 3. 영화 제목 가져오기
                JsonNode movieDetails = tmdbService.getMovieDetails(movieId);
                String title = movieDetails.get("title").asText();

                System.out.println("\n[" + (i + 1) + "/" + allSummaries.size() + "] " + title + " (ID: " + movieId + ")");

                // 4. 리뷰 상세 정보 가져오기
                List<Map<String, Object>> reviewsDetailed = tmdbService.getMovieReviewsDetailed(movieId, 20);

                if (reviewsDetailed.isEmpty()) {
                    System.out.println("→ 리뷰 없음, 스킵");
                    skipCount++;
                    continue;
                }

                System.out.println("→ 리뷰 " + reviewsDetailed.size() + "개 수집");

                // 5. 원본 리뷰 DB 저장
                for (Map<String, Object> reviewData : reviewsDetailed) {
                    MovieReview reviewEntity = new MovieReview();
                    reviewEntity.setMovieId(movieId);
                    reviewEntity.setAuthor((String) reviewData.get("author"));
                    reviewEntity.setRating((Double) reviewData.get("rating"));
                    reviewEntity.setReviewText((String) reviewData.get("reviewText"));
                    movieReviewRepository.save(reviewEntity);
                }

                System.out.println("✅ 원본 리뷰 저장 완료!");
                successCount++;

                // API 부담 줄이기
                Thread.sleep(1500);

            } catch (Exception e) {
                System.out.println("❌ 실패: " + e.getMessage());
                failCount++;
            }
        }

        System.out.println("\n=== 재수집 완료 ===");
        System.out.println("성공: " + successCount);
        System.out.println("스킵: " + skipCount);
        System.out.println("실패: " + failCount);
    }

    // 인기 영화도 동일하게 수정 (collectPopularMovieReviews 메서드도 위와 동일하게)

    // 매월 자동 수집
    @Scheduled(cron = "0 0 3 1 * *")
    public void monthlyAutoCollection() {
        System.out.println("\n🔄 [자동 수집] 매월 인기 영화 업데이트 시작!");
        try {
            collectPopularMovieReviews(30);
            System.out.println("✅ [자동 수집] 완료!");
        } catch (Exception e) {
            System.out.println("❌ [자동 수집] 실패: " + e.getMessage());
            e.printStackTrace();
        }
    }
}