package com.airportkr.domain.flight.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FlightStatusTest {

  @Test
  void 원문을_정규화한다() {
    assertThat(FlightStatus.from(null)).isEqualTo(FlightStatus.SCHEDULED);
    assertThat(FlightStatus.from(" ")).isEqualTo(FlightStatus.SCHEDULED);
    assertThat(FlightStatus.from("탑승중")).isEqualTo(FlightStatus.BOARDING);
    assertThat(FlightStatus.from("출발")).isEqualTo(FlightStatus.DEPARTED);
    assertThat(FlightStatus.from("도착")).isEqualTo(FlightStatus.ARRIVED);
    assertThat(FlightStatus.from("착륙")).isEqualTo(FlightStatus.LANDED);
    assertThat(FlightStatus.from("지연")).isEqualTo(FlightStatus.DELAYED);
    assertThat(FlightStatus.from("결항")).isEqualTo(FlightStatus.CANCELLED);
    assertThat(FlightStatus.from("사전결항")).isEqualTo(FlightStatus.CANCELLED);
    assertThat(FlightStatus.from("회항")).isEqualTo(FlightStatus.DIVERTED);
    assertThat(FlightStatus.from("확인중")).isEqualTo(FlightStatus.OTHER);
  }

  @Test
  void 수속과_탑승_단계를_나눈다() {
    assertThat(FlightStatus.from("수속중")).isEqualTo(FlightStatus.CHECK_IN);
    assertThat(FlightStatus.from("마감예정")).isEqualTo(FlightStatus.CHECK_IN_CLOSING);
    assertThat(FlightStatus.from("수속마감")).isEqualTo(FlightStatus.CHECK_IN_CLOSED);
    assertThat(FlightStatus.from("탑승준비")).isEqualTo(FlightStatus.BOARDING_SOON);
    assertThat(FlightStatus.from("탑승장 입장")).isEqualTo(FlightStatus.BOARDING_SOON);
    assertThat(FlightStatus.from("탑승마감")).isEqualTo(FlightStatus.BOARDING_CLOSED);
    assertThat(FlightStatus.from("탑승구 변경")).isEqualTo(FlightStatus.GATE_CHANGED);
    assertThat(FlightStatus.from("게이트변경")).isEqualTo(FlightStatus.GATE_CHANGED);
  }

  @Test
  void 화면에_보일_이름은_원문과_상관없이_같다() {
    assertThat(FlightStatus.from("게이트변경").labelOf("게이트변경")).isEqualTo("탑승구 변경");
    assertThat(FlightStatus.from("탑승구 변경").labelOf("탑승구 변경")).isEqualTo("탑승구 변경");
    assertThat(FlightStatus.from("사전결항").labelOf("사전결항")).isEqualTo("결항");
    assertThat(FlightStatus.from(null).labelOf(null)).isEqualTo("예정");
  }

  @Test
  void 모르는_상태는_원문을_이름으로_쓴다() {
    assertThat(FlightStatus.from(" 확인중 ").labelOf(" 확인중 ")).isEqualTo("확인중");
  }

  @Test
  void 공백은_무시한다() {
    assertThat(FlightStatus.from(" 출발 ")).isEqualTo(FlightStatus.DEPARTED);
    assertThat(FlightStatus.from("탑승장입장")).isEqualTo(FlightStatus.BOARDING_SOON);
    assertThat(FlightStatus.from("탑승구변경")).isEqualTo(FlightStatus.GATE_CHANGED);
  }
}
