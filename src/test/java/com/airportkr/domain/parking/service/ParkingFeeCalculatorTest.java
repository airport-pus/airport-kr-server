package com.airportkr.domain.parking.service;

import com.airportkr.common.config.ParkingFeeProperties;
import com.airportkr.domain.parking.presentation.dto.value.DayRule;
import com.airportkr.domain.parking.presentation.dto.value.DayType;
import com.airportkr.domain.parking.service.dto.FeeCalculation;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

// 기대값은 docs/external-apis.md 3-5-2 "검증 사례"(한국공항공사 공식 계산기 결과)와 3-5(인천 약관·계산기)
class ParkingFeeCalculatorTest {

  private static final TestRate PUS_P1P2_SMALL = new TestRate(30, 900, 10, 300, 10000, 15000);
  private static final TestRate PUS_P1P2_LARGE = new TestRate(30, 1200, 10, 400, 9000, 13000);
  private static final TestRate GMP_DOMESTIC_SMALL = new TestRate(30, 1000, 15, 500, 20000, 30000);
  private static final TestRate CJU_P1_SMALL = new TestRate(30, 600, 10, 200, 10000, 15000);
  private static final TestRate CJU_P2_SMALL = new TestRate(30, 600, 10, 200, 9000, 13500);
  private static final TestRate ICN_SHORT = new TestRate(30, 1200, 15, 600, 24000, 24000);
  private static final TestRate ICN_LONG_SMALL = new TestRate(60, 1000, 60, 1000, 9000, 9000);
  private static final TestRate ICN_LONG_LARGE = new TestRate(30, 1200, 30, 1200, 12000, 12000);
  private static final TestRate ICN_CARGO_SMALL = new TestRate(60, 500, 15, 500, 10000, 10000);

  private record TestRate(int baseMinutes, int baseFee, int unitMinutes, int unitFee, int maxWeekday, int maxHoliday) {
    ParkingFeeProperties.Rate toRate() {
      ParkingFeeProperties.Rate rate = new ParkingFeeProperties.Rate();
      rate.setBaseMinutes(baseMinutes);
      rate.setBaseFee(baseFee);
      rate.setUnitMinutes(unitMinutes);
      rate.setUnitFee(unitFee);
      rate.setMaxWeekday(maxWeekday);
      rate.setMaxHoliday(maxHoliday);
      return rate;
    }
  }

  // 2026-12-03 은 목요일
  private static LocalDateTime dec(int day, int hour, int minute) {
    return LocalDateTime.of(2026, 12, day, hour, minute);
  }

  private static int kac(TestRate rate, int freeMinutes, LocalDateTime entry, LocalDateTime exit) {
    return kac(rate, freeMinutes, entry, exit, Set.of(), 0);
  }

  private static int kac(TestRate rate, int freeMinutes, LocalDateTime entry, LocalDateTime exit,
                         Set<LocalDate> holidays, int discountRate) {
    return ParkingFeeCalculator.calculate(rate.toRate(), DayRule.WEEKDAY_HOLIDAY, freeMinutes, entry, exit, holidays, discountRate).fee();
  }

  private static int icn(TestRate rate, int freeMinutes, LocalDateTime entry, LocalDateTime exit) {
    return ParkingFeeCalculator.calculate(rate.toRate(), DayRule.ALL_DAYS, freeMinutes, entry, exit, Set.of(), 0).fee();
  }

  @Test
  void 무료_시간_이하는_0원_넘으면_처음부터_정상요금() {
    assertThat(kac(PUS_P1P2_SMALL, 20, dec(3, 10, 0), dec(3, 10, 20))).isEqualTo(0);
    assertThat(kac(PUS_P1P2_SMALL, 20, dec(3, 10, 0), dec(3, 10, 21))).isEqualTo(900);
  }

  @Test
  void 기본요금과_추가요금() {
    assertThat(kac(PUS_P1P2_SMALL, 20, dec(3, 10, 0), dec(3, 12, 0))).isEqualTo(3600);
    assertThat(kac(PUS_P1P2_LARGE, 20, dec(3, 10, 0), dec(3, 12, 0))).isEqualTo(4800);
    assertThat(kac(GMP_DOMESTIC_SMALL, 10, dec(3, 10, 0), dec(3, 12, 0))).isEqualTo(4000);
    assertThat(kac(GMP_DOMESTIC_SMALL, 10, dec(3, 10, 0), dec(3, 10, 11))).isEqualTo(1000);
    assertThat(kac(CJU_P1_SMALL, 10, dec(3, 10, 0), dec(3, 10, 11))).isEqualTo(600);
  }

  @Test
  void 제주_화물은_무료_15분() {
    assertThat(kac(CJU_P1_SMALL, 15, dec(3, 10, 0), dec(3, 10, 15))).isEqualTo(0);
    assertThat(kac(CJU_P1_SMALL, 15, dec(3, 10, 0), dec(3, 10, 16))).isEqualTo(600);
  }

  @Test
  void 감면율을_적용하고_원_단위_이하는_버린다() {
    assertThat(kac(PUS_P1P2_SMALL, 20, dec(3, 10, 0), dec(3, 12, 0), Set.of(), 50)).isEqualTo(1800);
    assertThat(kac(PUS_P1P2_SMALL, 20, dec(3, 10, 0), dec(3, 12, 0), Set.of(), 20)).isEqualTo(2880);
  }

  @Test
  void 하루_최대요금으로_상한() {
    assertThat(kac(PUS_P1P2_SMALL, 20, dec(3, 10, 0), dec(4, 9, 30))).isEqualTo(10000);
    assertThat(kac(CJU_P2_SMALL, 10, dec(3, 10, 0), dec(4, 9, 0))).isEqualTo(9000);
  }

  @Test
  void 둘째_구간부터는_기본요금_없이_단위요금() {
    assertThat(kac(PUS_P1P2_SMALL, 20, dec(3, 10, 0), dec(4, 10, 5))).isEqualTo(10300);
    assertThat(kac(PUS_P1P2_SMALL, 20, dec(3, 10, 0), dec(4, 20, 0))).isEqualTo(25000);
    assertThat(kac(PUS_P1P2_SMALL, 20, dec(3, 10, 0), dec(5, 12, 0))).isEqualTo(28600);
  }

  @Test
  void 구간의_요일은_구간_시작_시각으로_정한다() {
    assertThat(kac(PUS_P1P2_SMALL, 20, dec(3, 20, 0), dec(4, 19, 0))).isEqualTo(10000);
  }

  @Test
  void 평일_공휴일은_휴일_상한() {
    LocalDateTime entry = LocalDateTime.of(2026, 6, 3, 10, 0);
    LocalDateTime exit = LocalDateTime.of(2026, 6, 4, 9, 0);

    assertThat(kac(PUS_P1P2_SMALL, 20, entry, exit, Set.of(LocalDate.of(2026, 6, 3)), 0)).isEqualTo(15000);
    assertThat(kac(PUS_P1P2_SMALL, 20, entry, exit, Set.of(), 0)).isEqualTo(10000);
  }

  @Test
  void 구간_내역() {
    FeeCalculation calculation = ParkingFeeCalculator.calculate(
        PUS_P1P2_SMALL.toRate(), DayRule.WEEKDAY_HOLIDAY, 20, dec(3, 10, 0), dec(5, 12, 0), Set.of(), 0);

    assertThat(calculation.feeBeforeDiscount()).isEqualTo(28600);
    assertThat(calculation.blocks()).hasSize(3);
    assertThat(calculation.blocks().get(0))
        .isEqualTo(new FeeCalculation.Block(dec(3, 10, 0), dec(4, 10, 0), DayType.WEEKDAY, 10000, true));
    assertThat(calculation.blocks().get(1))
        .isEqualTo(new FeeCalculation.Block(dec(4, 10, 0), dec(5, 10, 0), DayType.HOLIDAY, 15000, true));
    assertThat(calculation.blocks().get(2))
        .isEqualTo(new FeeCalculation.Block(dec(5, 10, 0), dec(5, 12, 0), DayType.HOLIDAY, 3600, false));
  }

  @Test
  void 정확히_24시간이면_구간은_하나() {
    FeeCalculation calculation = ParkingFeeCalculator.calculate(
        PUS_P1P2_SMALL.toRate(), DayRule.WEEKDAY_HOLIDAY, 20, dec(3, 10, 0), dec(4, 10, 0), Set.of(), 0);

    assertThat(calculation.blocks()).hasSize(1);
    assertThat(calculation.fee()).isEqualTo(10000);
  }

  @Test
  void 무료면_구간_내역이_없다() {
    FeeCalculation calculation = ParkingFeeCalculator.calculate(
        PUS_P1P2_SMALL.toRate(), DayRule.WEEKDAY_HOLIDAY, 20, dec(3, 10, 0), dec(3, 10, 5), Set.of(), 50);

    assertThat(calculation.fee()).isEqualTo(0);
    assertThat(calculation.blocks()).isEmpty();
  }

  @Test
  void 인천_단기() {
    assertThat(icn(ICN_SHORT, 10, dec(3, 10, 0), dec(3, 10, 31))).isEqualTo(1800);
    assertThat(icn(ICN_SHORT, 10, dec(3, 10, 0), dec(4, 10, 10))).isEqualTo(24600);
  }

  @Test
  void 인천_장기_소형과_대형() {
    assertThat(icn(ICN_LONG_SMALL, 10, dec(3, 10, 0), dec(3, 12, 0))).isEqualTo(2000);
    assertThat(icn(ICN_LONG_LARGE, 10, dec(3, 10, 0), dec(3, 12, 0))).isEqualTo(4800);
  }

  @Test
  void 인천_화물은_45분_무료_이후_15분마다_500원() {
    assertThat(icn(ICN_CARGO_SMALL, 45, dec(3, 10, 0), dec(3, 10, 45))).isEqualTo(0);
    assertThat(icn(ICN_CARGO_SMALL, 45, dec(3, 10, 0), dec(3, 10, 46))).isEqualTo(500);
    assertThat(icn(ICN_CARGO_SMALL, 45, dec(3, 10, 0), dec(3, 11, 1))).isEqualTo(1000);
    assertThat(icn(ICN_CARGO_SMALL, 45, dec(3, 10, 0), dec(3, 11, 16))).isEqualTo(1500);
  }

  @Test
  void 인천은_요일_구분_없이_ALL_DAYS() {
    FeeCalculation calculation = ParkingFeeCalculator.calculate(
        ICN_SHORT.toRate(), DayRule.ALL_DAYS, 10, dec(3, 10, 0), dec(4, 10, 10), Set.of(), 0);

    assertThat(calculation.blocks()).extracting(FeeCalculation.Block::dayType)
        .containsExactly(DayType.ALL_DAYS, DayType.ALL_DAYS);
  }
}
