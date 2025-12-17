package com.movietalk.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.LocalDateTime;

@Entity
@Table(name = "review_summaries")
@Getter
@Setter
@NoArgsConstructor
public class ReviewSummary {

    @Id
    private Integer movieId;  // TMDB 영화 ID

    // 기본 통계
    private Integer positiveRatio;  // 긍정 비율 (0-100)
    private Integer totalReviewsAnalyzed;  // 분석한 리뷰 수

    // 감정/분위기
    @Column(length = 500)
    private String emotionKeywords;  // "따뜻한,감동적인,잔잔한"

    @Column(length = 200)
    private String mood;  // "무거운,진지한"

    // 관객 평가
    @Column(length = 500)
    private String praisePoints;  // "연기력,영상미,OST"

    @Column(length = 500)
    private String criticismPoints;  // "느린 템포,예측 가능한 결말"

    // 추천 상황
    @Column(length = 200)
    private String recommendedCompanion;  // "혼자,가족,친구,데이트"

    @Column(length = 200)
    private String recommendedTime;  // "밤,주말,비오는날"

    // AI 요약본
    @Column(length = 2000)
    private String summaryText;  // Gemini 생성 요약

    // 메타 정보
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}