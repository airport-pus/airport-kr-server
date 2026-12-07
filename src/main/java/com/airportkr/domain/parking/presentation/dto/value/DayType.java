package com.airportkr.domain.parking.presentation.dto.value;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(enumAsRef = true, description = """
      24시간 구간에 적용한 요금 구분

      - `WEEKDAY`: 평일 요금 (월~목)
      - `HOLIDAY`: 휴일 요금 (금~일, 법정공휴일)
      - `ALL_DAYS`: 요일 구분 없음 (인천)""")
public enum DayType {

  WEEKDAY,
  HOLIDAY,
  ALL_DAYS
}
