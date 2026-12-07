package com.airportkr.common.config;

import com.airportkr.domain.airport.domain.Airport;
import com.airportkr.domain.airport.domain.Terminal;
import com.airportkr.domain.parking.presentation.dto.value.DayRule;
import com.airportkr.domain.parking.service.ParkingFeeCalculator;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

// parking-fees.yml 이 application.yml 의 config import 로 실제로 읽히는지 확인한다.
@SpringJUnitConfig(classes = ParkingFeePropertiesTest.TestConfig.class, initializers = ConfigDataApplicationContextInitializer.class)
class ParkingFeePropertiesTest {

  @Configuration
  @EnableConfigurationProperties(ParkingFeeProperties.class)
  static class TestConfig {
  }

  @Autowired
  private ParkingFeeProperties parkingFeeProperties;

  private ParkingFeeProperties.FeeGroup group(String id) {
    return parkingFeeProperties.getGroups().stream()
        .filter(group -> group.getId().equals(id))
        .findFirst()
        .orElseThrow();
  }

  @Test
  void 요금표_12개를_읽는다() {
    assertThat(parkingFeeProperties.getGroups())
        .extracting(ParkingFeeProperties.FeeGroup::getId)
        .containsExactly(
            "GMP-DOMESTIC", "GMP-INTERNATIONAL", "GMP-CARGO",
            "PUS-P1P2", "PUS-P3",
            "CJU-P1", "CJU-CARGO", "CJU-P2",
            "ICN-SHORT", "ICN-LONG", "ICN-RESERVED", "ICN-CARGO");
  }

  @Test
  void 김해_P1P2_값() {
    ParkingFeeProperties.FeeGroup group = group("PUS-P1P2");

    assertThat(group.getAirport()).isEqualTo(Airport.PUS);
    assertThat(group.getName()).isEqualTo("P1, P2 여객주차장");
    assertThat(group.getDayRule()).isEqualTo(DayRule.WEEKDAY_HOLIDAY);
    assertThat(group.getFreeMinutes()).isEqualTo(20);
    assertThat(group.getSmall().getBaseMinutes()).isEqualTo(30);
    assertThat(group.getSmall().getBaseFee()).isEqualTo(900);
    assertThat(group.getSmall().getUnitMinutes()).isEqualTo(10);
    assertThat(group.getSmall().getUnitFee()).isEqualTo(300);
    assertThat(group.getSmall().getMaxWeekday()).isEqualTo(10000);
    assertThat(group.getSmall().getMaxHoliday()).isEqualTo(15000);
    assertThat(group.getLarge().getBaseFee()).isEqualTo(1200);
    assertThat(group.getLarge().getMaxWeekday()).isEqualTo(9000);
  }

  // 실제 yml 의 모든 요금표 × 차종: 무료+1분 = 기본요금, 목요일 24시간 = 평일 최대, 금요일 24시간 = 휴일 최대
  @Test
  void 모든_요금표가_기본요금과_하루_최대요금대로_계산된다() {
    LocalDateTime thursday = LocalDateTime.of(2026, 12, 3, 10, 0);
    LocalDateTime friday = LocalDateTime.of(2026, 12, 4, 10, 0);
    SoftAssertions softly = new SoftAssertions();

    for (ParkingFeeProperties.FeeGroup group : parkingFeeProperties.getGroups()) {
      for (ParkingFeeProperties.Rate rate : Arrays.asList(group.getSmall(), group.getLarge())) {
        if (rate == null) {
          continue;
        }
        String label = group.getId() + (rate == group.getSmall() ? " 소형" : " 대형");
        int free = group.getFreeMinutes();

        softly.assertThat(fee(group, rate, thursday, thursday.plusMinutes(free)))
            .as(label + " 무료 시간").isZero();
        softly.assertThat(fee(group, rate, thursday, thursday.plusMinutes(free + 1)))
            .as(label + " 무료+1분").isEqualTo(rate.getBaseFee());
        softly.assertThat(fee(group, rate, thursday, thursday.plusHours(24)))
            .as(label + " 목요일 24시간").isEqualTo(rate.getMaxWeekday());
        softly.assertThat(fee(group, rate, friday, friday.plusHours(24)))
            .as(label + " 금요일 24시간").isEqualTo(rate.getMaxHoliday());
      }
    }
    softly.assertAll();
  }

  private static int fee(ParkingFeeProperties.FeeGroup group, ParkingFeeProperties.Rate rate,
                         LocalDateTime entryAt, LocalDateTime exitAt) {
    return ParkingFeeCalculator.calculate(rate, group.getDayRule(), group.getFreeMinutes(), entryAt, exitAt, Set.of(), 0)
        .fee();
  }

  @Test
  void 인천_단기는_대형이_없다() {
    ParkingFeeProperties.FeeGroup group = group("ICN-SHORT");

    assertThat(group.getDayRule()).isEqualTo(DayRule.ALL_DAYS);
    assertThat(group.getLarge()).isNull();
    assertThat(group("ICN-LONG").getLarge().getMaxWeekday()).isEqualTo(12000);
    assertThat(group("ICN-CARGO").getFreeMinutes()).isEqualTo(45);
  }

  // 2026-12-02 현황 API가 돌려준 주차장 이름이 모두 대응표에 있어야 한다 (docs/external-apis.md 3-6)
  @Test
  void 현황_API의_주차장_이름이_모두_대응표에_있다() {
    assertThat(sourceNames(Airport.GMP)).containsExactly(
        "국내선 제1주차장", "국내선 제2주차장", "국제선 주차빌딩", "국제선 지하", "화물청사");
    assertThat(sourceNames(Airport.PUS)).containsExactly("P1 여객주차장", "P2 여객주차장", "P3 여객(화물)");
    assertThat(sourceNames(Airport.CJU)).containsExactly("P1주차장", "P2장기주차장", "화물주차장");
    assertThat(sourceNames(Airport.ICN)).containsExactly(
        "T1 단기주차장지하1층", "T1 단기주차장지하2층", "T1 단기주차장지하3층", "T1 단기주차장지상층",
        "T1 장기 P1 주차장", "T1 장기 P1 주차타워", "T1 장기 P2 주차장", "T1 장기 P2 주차타워", "T1 장기 P3 주차장",
        "T1 P5 예약주차장",
        "T2 단기주차장지하M층", "T2 단기주차장지상1층", "T2 단기주차장지상2층", "T2 단기주차장지상3층", "T2 단기주차장지상4층",
        "T2 장기 주차장", "T2 P1 장기주차타워", "T2 P2 장기주차타워", "T2 예약 주차장");
  }

  private List<String> sourceNames(Airport airport) {
    return parkingFeeProperties.getLots().stream()
        .filter(lot -> lot.getAirport() == airport)
        .map(ParkingFeeProperties.Lot::getSourceName)
        .toList();
  }

  @Test
  void 주차장은_요금표와_터미널로_연결된다() {
    ParkingFeeProperties.Lot gimpoUnderground = lot("GMP-INTL-UNDERGROUND");
    assertThat(gimpoUnderground.getFeeGroupId()).isEqualTo("GMP-INTERNATIONAL");
    assertThat(gimpoUnderground.getTerminal()).isNull();

    ParkingFeeProperties.Lot incheonReserved = lot("ICN-T2-RESERVED");
    assertThat(incheonReserved.getFeeGroupId()).isEqualTo("ICN-RESERVED");
    assertThat(incheonReserved.getTerminal()).isEqualTo(Terminal.T2);

    assertThat(lot("PUS-P2").getFeeGroupId()).isEqualTo("PUS-P1P2");
    assertThat(lot("CJU-P2").getFeeGroupId()).isEqualTo("CJU-P2");
  }

  private ParkingFeeProperties.Lot lot(String id) {
    return parkingFeeProperties.getLots().stream()
        .filter(lot -> lot.getId().equals(id))
        .findFirst()
        .orElseThrow();
  }
}
