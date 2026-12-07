package com.airportkr.domain.congestion.service.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

// 인천국제공항공사 출국장 혼잡도(T1·T2) 응답 항목 (숫자도 문자열로 온다)
@JsonIgnoreProperties(ignoreUnknown = true)
public record IiacCongestionInfo(
    String gateId,
    String terminalId,
    String waitTime,
    String waitLength,
    String occurtime,
    String operatingTime
) {
}
