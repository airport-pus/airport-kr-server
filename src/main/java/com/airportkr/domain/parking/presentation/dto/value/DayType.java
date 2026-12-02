package com.airportkr.domain.parking.presentation.dto.value;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "24시간 구간에 적용한 요금 구분")
public enum DayType {

  @Schema(description = "평일 요금 (월~목)")
  WEEKDAY,

  @Schema(description = "휴일 요금 (금~일, 법정공휴일)")
  HOLIDAY,

  @Schema(description = "요일 구분 없음 (인천)")
  ALL_DAYS
}
