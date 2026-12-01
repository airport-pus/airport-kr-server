package com.airportkr.domain.flight.service;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class FlightTimeParserTest {

  private static final LocalDate DATE = LocalDate.of(2026, 12, 1);

  @Test
  void 네자리_시각() {
    assertThat(FlightTimeParser.atTime(DATE, "0630")).isEqualTo(LocalDateTime.of(2026, 12, 1, 6, 30));
  }

  @Test
  void 세자리_시각은_앞에_0을_붙여_읽는다() {
    assertThat(FlightTimeParser.atTime(DATE, "630")).isEqualTo(LocalDateTime.of(2026, 12, 1, 6, 30));
  }

  @Test
  void 이십사시는_다음날_0시() {
    assertThat(FlightTimeParser.atTime(DATE, "2400")).isEqualTo(LocalDateTime.of(2026, 12, 2, 0, 0));
  }

  @Test
  void 형식이_맞지_않으면_null() {
    assertThat(FlightTimeParser.atTime(DATE, "")).isNull();
    assertThat(FlightTimeParser.atTime(DATE, null)).isNull();
    assertThat(FlightTimeParser.atTime(DATE, "07:00")).isNull();
    assertThat(FlightTimeParser.atTime(DATE, "0790")).isNull();
    assertThat(FlightTimeParser.parseDateTime("2026120106")).isNull();
  }

  @Test
  void 날짜와_시각() {
    assertThat(FlightTimeParser.parseDateTime("202612010610")).isEqualTo(LocalDateTime.of(2026, 12, 1, 6, 10));
  }
}
