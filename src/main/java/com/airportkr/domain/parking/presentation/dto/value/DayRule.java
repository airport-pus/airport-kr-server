package com.airportkr.domain.parking.presentation.dto.value;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "요일 구분 방식")
public enum DayRule {

  @Schema(description = "평일(월~목) / 휴일(금~일, 법정공휴일) 요금 구분 (김포·김해·제주)")
  WEEKDAY_HOLIDAY,

  @Schema(description = "요일 구분 없음 (인천)")
  ALL_DAYS
}
