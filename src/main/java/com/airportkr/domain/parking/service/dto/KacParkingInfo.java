package com.airportkr.domain.parking.service.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

// 한국공항공사 parking-congestion/info 응답 항목 (대수는 1620.0 처럼 실수로 온다)
@JsonIgnoreProperties(ignoreUnknown = true)
public record KacParkingInfo(
    String parkingAirportCodeName,
    String parkingCongestion,
    Double parkingOccupiedSpace,
    Double parkingTotalSpace,
    String sysGetdate,
    String sysGettime
) {
}
