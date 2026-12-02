package com.airportkr.domain.holiday.service.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

// 한국천문연구원 특일 정보(getRestDeInfo) 응답 항목. locdate 는 숫자(20261225)로 온다.
@JsonIgnoreProperties(ignoreUnknown = true)
public record HolidayInfo(
    String locdate,
    String dateName,
    String isHoliday
) {
}
