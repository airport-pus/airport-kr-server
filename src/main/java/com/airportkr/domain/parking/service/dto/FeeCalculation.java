package com.airportkr.domain.parking.service.dto;

import com.airportkr.domain.parking.presentation.dto.value.DayType;

import java.time.LocalDateTime;
import java.util.List;

public record FeeCalculation(
    int feeBeforeDiscount,
    int fee,
    List<Block> blocks
) {

  // 입차 시각부터 나눈 24시간 구간 하나
  public record Block(
      LocalDateTime startAt,
      LocalDateTime endAt,
      DayType dayType,
      int fee,
      boolean capped
  ) {
  }
}
