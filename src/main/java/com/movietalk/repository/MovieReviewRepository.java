package com.movietalk.repository;

import com.movietalk.entity.MovieReview;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MovieReviewRepository extends JpaRepository<MovieReview, Long> {

    // 특정 영화의 모든 리뷰 조회
    List<MovieReview> findByMovieId(Integer movieId);

    // 특정 영화의 리뷰 개수
    long countByMovieId(Integer movieId);

    // 특정 영화의 리뷰 존재 여부
    boolean existsByMovieId(Integer movieId);
}