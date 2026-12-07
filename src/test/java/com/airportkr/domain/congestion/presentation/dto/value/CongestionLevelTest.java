package com.airportkr.domain.congestion.presentation.dto.value;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CongestionLevelTest {

  @Test
  void 대기시간_20_40_60분_경계() {
    assertThat(CongestionLevel.fromWaitMinutes(0)).isEqualTo(CongestionLevel.SMOOTH);
    assertThat(CongestionLevel.fromWaitMinutes(19)).isEqualTo(CongestionLevel.SMOOTH);
    assertThat(CongestionLevel.fromWaitMinutes(20)).isEqualTo(CongestionLevel.NORMAL);
    assertThat(CongestionLevel.fromWaitMinutes(39)).isEqualTo(CongestionLevel.NORMAL);
    assertThat(CongestionLevel.fromWaitMinutes(40)).isEqualTo(CongestionLevel.CONGESTED);
    assertThat(CongestionLevel.fromWaitMinutes(59)).isEqualTo(CongestionLevel.CONGESTED);
    assertThat(CongestionLevel.fromWaitMinutes(60)).isEqualTo(CongestionLevel.VERY_CONGESTED);
  }

  @Test
  void 한국공항공사_레벨_값() {
    assertThat(CongestionLevel.fromLevel(0.0)).isEqualTo(CongestionLevel.CLOSED);
    assertThat(CongestionLevel.fromLevel(1.0)).isEqualTo(CongestionLevel.SMOOTH);
    assertThat(CongestionLevel.fromLevel(2.0)).isEqualTo(CongestionLevel.NORMAL);
    assertThat(CongestionLevel.fromLevel(3.0)).isEqualTo(CongestionLevel.CONGESTED);
    assertThat(CongestionLevel.fromLevel(4.0)).isEqualTo(CongestionLevel.VERY_CONGESTED);
    assertThat(CongestionLevel.fromLevel(5.0)).isEqualTo(CongestionLevel.CLOSED);
    assertThat(CongestionLevel.fromLevel(null)).isEqualTo(CongestionLevel.CLOSED);
  }

  @Test
  void 레벨_번호와_이름() {
    assertThat(CongestionLevel.CLOSED.getLevel()).isZero();
    assertThat(CongestionLevel.CLOSED.getLabel()).isEqualTo("미운영");
    assertThat(CongestionLevel.VERY_CONGESTED.getLevel()).isEqualTo(4);
    assertThat(CongestionLevel.VERY_CONGESTED.getLabel()).isEqualTo("매우혼잡");
  }
}
