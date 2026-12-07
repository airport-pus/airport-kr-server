package com.airportkr.domain.parking.service.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

// 인천국제공항공사 StatusOfParking/getTrackingParking 응답 항목 (숫자도 문자열로 온다)
@JsonIgnoreProperties(ignoreUnknown = true)
public record IiacParkingInfo(
    String floor,
    String parking,
    String parkingarea,
    String datetm
) {
}
