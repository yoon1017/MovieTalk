package com.movietalk.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.LocalDateTime;

@Entity
@Table(name = "movie_reviews", indexes = {
        @Index(name = "idx_movie_id", columnList = "movieId")
})
@Getter
@Setter
@NoArgsConstructor
public class MovieReview {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Integer movieId;  // TMDB 영화 ID

    @Column(length = 255)
    private String author;  // 리뷰 작성자

    private Double rating;  // 평점 (1-10)

    @Column(columnDefinition = "TEXT")
    private String reviewText;  // 리뷰 전체 내용

    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}