package com.movietalk.dto;

import lombok.Getter;
import lombok.Setter;
import java.util.List;

@Getter
@Setter
public class CriteriaDto {
    private List<String> genres;    // ["스릴러"]
    private List<String> keywords;  // ["반전"]
}