package com.airportkr.domain.flight.service.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

// 한국공항공사 flight-status/info 응답 항목
@JsonIgnoreProperties(ignoreUnknown = true)
public record KacFlightInfo(
    String airFln,
    String airlineKorean,
    String std,
    String etd,
    String io,
    String line,
    String gate,
    String rmkKor,
    String city,
    String airport,
    String boardingKor,
    String arrivedKor
) {
}
