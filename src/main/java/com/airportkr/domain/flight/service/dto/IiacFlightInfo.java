package com.airportkr.domain.flight.service.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

// 인천국제공항공사 여객기 운항 현황(T1·T2) 응답 항목
@JsonIgnoreProperties(ignoreUnknown = true)
public record IiacFlightInfo(
    String fid,
    String flightId,
    String codeshare,
    String masterFlightId,
    String airline,
    String airport,
    String airportCode,
    String scheduleDatetime,
    String estimatedDatetime,
    String remark,
    String gateNumber,
    String typeOfFlight
) {
}
