package com.movietalk.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
public class OttProvider {
    private String providerName;    // "Netflix"
    private String logoPath;        // "/logo.jpg"
}