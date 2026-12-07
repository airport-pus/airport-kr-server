package com.airportkr.domain.flight.presentation.dto;

import com.airportkr.domain.flight.domain.Flight;
import com.airportkr.domain.flight.domain.FlightStatus;
import com.airportkr.domain.flight.presentation.dto.value.LineType;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class FlightResponseTest {

  private static Flight flight(String statusLabel) {
    return new Flight("KE1505", List.of(), "대한항공", LineType.DOMESTIC, "PUS", "부산/김해", "CJU", "제주",
        LocalDateTime.of(2026, 12, 1, 6, 30), null, statusLabel, "31", null);
  }

  @Test
  void 상태는_정해진_이름과_원문을_함께_준다() {
    FlightResponse response = FlightResponse.from(flight("게이트변경"));

    assertThat(response.status()).isEqualTo(FlightStatus.GATE_CHANGED);
    assertThat(response.statusLabel()).isEqualTo("탑승구 변경");
    assertThat(response.statusText()).isEqualTo("게이트변경");
  }

  @Test
  void 원문이_비어_있으면_원문은_null이고_이름은_예정() {
    FlightResponse response = FlightResponse.from(flight(" "));

    assertThat(response.status()).isEqualTo(FlightStatus.SCHEDULED);
    assertThat(response.statusLabel()).isEqualTo("예정");
    assertThat(response.statusText()).isNull();
  }
}
