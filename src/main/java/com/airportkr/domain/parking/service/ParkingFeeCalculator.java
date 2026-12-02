package com.airportkr.domain.parking.service;

import com.airportkr.common.config.ParkingFeeProperties;
import com.airportkr.domain.parking.presentation.dto.value.DayRule;
import com.airportkr.domain.parking.presentation.dto.value.DayType;
import com.airportkr.domain.parking.service.dto.FeeCalculation;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

// 주차요금 계산 규칙 (docs/external-apis.md 3-5-2 "요금 계산 규칙", 공식 계산기로 검증)
public class ParkingFeeCalculator {

  private static final long BLOCK_MINUTES = 24 * 60;

  private ParkingFeeCalculator() {
  }

  public static FeeCalculation calculate(ParkingFeeProperties.Rate rate, DayRule dayRule, int freeMinutes,
                                         LocalDateTime entryAt, LocalDateTime exitAt,
                                         Set<LocalDate> holidays, int discountRate) {
    long totalMinutes = Duration.between(entryAt, exitAt).toMinutes();
    // 무료 시간 이하이면 0원, 넘으면 처음부터 정상 요금
    if (totalMinutes <= freeMinutes) {
      return new FeeCalculation(0, 0, List.of());
    }

    List<FeeCalculation.Block> blocks = new ArrayList<>();
    long sum = 0;
    for (LocalDateTime start = entryAt; start.isBefore(exitAt); start = start.plusMinutes(BLOCK_MINUTES)) {
      LocalDateTime end = start.plusMinutes(BLOCK_MINUTES).isBefore(exitAt) ? start.plusMinutes(BLOCK_MINUTES) : exitAt;
      long minutes = Duration.between(start, end).toMinutes();
      DayType dayType = dayTypeOf(start, dayRule, holidays);

      long raw = blocks.isEmpty() ? firstBlockFee(rate, minutes) : laterBlockFee(rate, minutes);
      int max = dayType == DayType.HOLIDAY ? rate.getMaxHoliday() : rate.getMaxWeekday();
      boolean capped = raw > max;
      int fee = (int) Math.min(raw, max);

      blocks.add(new FeeCalculation.Block(start, end, dayType, fee, capped));
      sum += fee;
    }

    int feeBeforeDiscount = (int) sum;
    int fee = (int) (sum * (100 - discountRate) / 100);
    return new FeeCalculation(feeBeforeDiscount, fee, List.copyOf(blocks));
  }

  // 첫 구간: 기본요금 + 초과분은 단위마다
  private static long firstBlockFee(ParkingFeeProperties.Rate rate, long minutes) {
    if (minutes <= rate.getBaseMinutes()) {
      return rate.getBaseFee();
    }
    return rate.getBaseFee() + ceilDiv(minutes - rate.getBaseMinutes(), rate.getUnitMinutes()) * rate.getUnitFee();
  }

  // 둘째 구간부터: 기본요금 없이 단위마다
  private static long laterBlockFee(ParkingFeeProperties.Rate rate, long minutes) {
    return ceilDiv(minutes, rate.getUnitMinutes()) * rate.getUnitFee();
  }

  // 구간의 평일·휴일은 구간 시작 시각으로 정한다. 휴일 = 금·토·일 또는 공휴일
  private static DayType dayTypeOf(LocalDateTime start, DayRule dayRule, Set<LocalDate> holidays) {
    if (dayRule == DayRule.ALL_DAYS) {
      return DayType.ALL_DAYS;
    }
    DayOfWeek day = start.getDayOfWeek();
    boolean holiday = day == DayOfWeek.FRIDAY || day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY
        || holidays.contains(start.toLocalDate());
    return holiday ? DayType.HOLIDAY : DayType.WEEKDAY;
  }

  private static long ceilDiv(long value, long unit) {
    return (value + unit - 1) / unit;
  }
}
