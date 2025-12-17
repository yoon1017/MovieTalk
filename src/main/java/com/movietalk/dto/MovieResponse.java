package com.movietalk.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;
import java.util.List;

@Getter
@Setter
@AllArgsConstructor
public class MovieResponse {
    private int id;
    private String title;
    private String overview;
    private String posterPath;
    private String recommendationReason;

    // 새로 추가된 필드
    private List<String> genres;        // ["SF", "액션"]
    private List<String> keywords;      // ["time loop", "aliens"]
    private double voteAverage;         // 7.8
    private List<OttProvider> ottProviders; //OTT 정보
}