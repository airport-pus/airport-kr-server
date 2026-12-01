package com.airportkr.domain.flight.service.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

// 한국공항공사 flight-status/depart, /arrival 응답 항목 (코드쉐어 대응표용)
@JsonIgnoreProperties(ignoreUnknown = true)
public record KacFlightResult(
    String flightid,
    String codeshare,
    String masterflightid,
    String scheduledatetime
) {
}
