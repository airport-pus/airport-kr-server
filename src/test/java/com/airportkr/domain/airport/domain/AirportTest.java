package com.airportkr.domain.airport.domain;

import com.airportkr.domain.airport.exception.AirportNotFoundException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AirportTest {

  @Test
  void 대소문자와_공백을_무시하고_찾는다() {
    assertThat(Airport.fromCode("pus")).isEqualTo(Airport.PUS);
    assertThat(Airport.fromCode(" Icn ")).isEqualTo(Airport.ICN);
  }

  @Test
  void 지원하지_않는_코드는_AirportNotFoundException() {
    assertThatThrownBy(() -> Airport.fromCode("TAE")).isInstanceOf(AirportNotFoundException.class);
    assertThatThrownBy(() -> Airport.fromCode(null)).isInstanceOf(AirportNotFoundException.class);
  }

  @Test
  void 운영기관과_터미널() {
    assertThat(Airport.ICN.getOperator()).isEqualTo(Operator.IIAC);
    assertThat(Airport.ICN.getTerminals()).containsExactly(Terminal.T1, Terminal.T2);
    assertThat(Airport.GMP.getOperator()).isEqualTo(Operator.KAC);
    assertThat(Airport.GMP.getTerminals()).isEmpty();
  }
}
