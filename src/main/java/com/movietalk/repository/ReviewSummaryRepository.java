package com.movietalk.repository;

import com.movietalk.entity.ReviewSummary;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ReviewSummaryRepository extends JpaRepository<ReviewSummary, Integer> {

    // 영화 ID로 요약 존재 여부 확인
    boolean existsByMovieId(Integer movieId);

    // 영화 ID로 요약 조회
    ReviewSummary findByMovieId(Integer movieId);
}