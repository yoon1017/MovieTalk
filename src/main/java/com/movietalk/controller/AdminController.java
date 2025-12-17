package com.movietalk.controller;

import com.movietalk.service.ReviewCollectionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
@CrossOrigin(origins = "*")
public class AdminController {

    @Autowired
    private ReviewCollectionService reviewCollectionService;

    // 인기 영화 리뷰 수집 (매월 자동)
    @PostMapping("/collect-reviews")
    public String collectReviews(@RequestParam(defaultValue = "10") int count) {
        new Thread(() -> {
            try {
                reviewCollectionService.collectPopularMovieReviews(count);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }).start();

        return "✅ 인기 영화 리뷰 수집 시작! " + count + "개 영화 처리 중...\n콘솔 로그를 확인하세요!";
    }

    // Top Rated 영화 리뷰 수집 (초기 데이터용)
    @PostMapping("/collect-top-rated")
    public String collectTopRated(@RequestParam(defaultValue = "100") int count) {
        new Thread(() -> {
            try {
                reviewCollectionService.collectTopRatedMovieReviews(count);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }).start();

        return "✅ Top Rated 영화 리뷰 수집 시작! " + count + "개 영화 처리 중...\n" +
                "약 " + (count * 3 / 60) + "분 소요 예상. 콘솔 로그를 확인하세요!";
    }
    // 기존 영화의 원본 리뷰만 재수집
    @PostMapping("/collect-missing-reviews")
    public String collectMissingReviews() {
        new Thread(() -> {
            try {
                reviewCollectionService.collectMissingReviews();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }).start();

        return "✅ 기존 영화의 원본 리뷰 수집 시작!\n" +
                "요약본은 있지만 원본 리뷰가 없는 영화들을 찾아 수집합니다.\n" +
                "콘솔 로그를 확인하세요!";
    }

    // H2 데이터베이스 확인용
    @GetMapping("/db-info")
    public String dbInfo() {
        return "H2 Console: http://localhost:8080/h2-console\n" +
                "JDBC URL: jdbc:h2:file:./data/movietalk\n" +
                "Username: sa\n" +
                "Password: (비어있음)";
    }
}