package com.airportkr.domain.parking.presentation.dto.value;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(enumAsRef = true, description = """
      요일 구분 방식

      - `WEEKDAY_HOLIDAY`: 평일(월~목) / 휴일(금~일, 법정공휴일) 요금 구분 (김포·김해·제주)
      - `ALL_DAYS`: 요일 구분 없음 (인천)""")
public enum DayRule {

  WEEKDAY_HOLIDAY,
  ALL_DAYS
}
