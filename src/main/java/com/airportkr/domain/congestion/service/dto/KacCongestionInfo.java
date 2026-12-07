package com.airportkr.domain.congestion.service.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

// 한국공항공사 airport-congestion/v1 응답 항목 (레벨은 1.0 처럼 실수로 온다)
@JsonIgnoreProperties(ignoreUnknown = true)
public record KacCongestionInfo(
    @JsonProperty("IATA_APCD") String airportCode,
    @JsonProperty("PRC_HR") String processedAt,
    @JsonProperty("CGDR_A_LVL") Double sectionALevel,
    @JsonProperty("CGDR_B_LVL") Double sectionBLevel,
    @JsonProperty("CGDR_C_LVL") Double sectionCLevel,
    @JsonProperty("CGDR_ALL_LVL") Double overallLevel
) {
}
