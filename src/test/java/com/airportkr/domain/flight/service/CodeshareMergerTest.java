package com.airportkr.domain.flight.service;

import com.airportkr.domain.flight.domain.Flight;
import com.airportkr.domain.flight.presentation.dto.value.LineType;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CodeshareMergerTest {

  private static final LocalDateTime AT_0700 = LocalDateTime.of(2026, 12, 1, 7, 0);
  private static final LocalDateTime AT_1900 = LocalDateTime.of(2026, 12, 1, 19, 0);

  private static Flight flight(String flightNumber, LocalDateTime scheduledAt) {
    return new Flight(flightNumber, List.of(), "항공사", LineType.DOMESTIC, "PUS", "부산/김해", "GMP", "서울/김포",
        scheduledAt, null, "", "3", null);
  }

  @Test
  void 마스터에_슬레이브_편명을_붙이고_슬레이브_행은_뺀다() {
    List<Flight> flights = List.of(
        flight("BX8685", AT_0700), flight("LJ3743", AT_0700), flight("OZ8105", AT_0700), flight("KE1505", AT_0700));
    Map<String, String> slaveToMaster = Map.of(
        Flight.key("LJ3743", AT_0700), Flight.key("BX8685", AT_0700),
        Flight.key("OZ8105", AT_0700), Flight.key("BX8685", AT_0700));

    List<Flight> merged = CodeshareMerger.merge(flights, slaveToMaster);

    assertThat(merged).extracting(Flight::flightNumber).containsExactly("BX8685", "KE1505");
    assertThat(merged.get(0).codeshareFlightNumbers()).containsExactly("LJ3743", "OZ8105");
    assertThat(merged.get(1).codeshareFlightNumbers()).isEmpty();
  }

  @Test
  void 마스터가_없는_슬레이브는_단독_행으로_남긴다() {
    List<Flight> merged = CodeshareMerger.merge(
        List.of(flight("CX5677", AT_0700)),
        Map.of(Flight.key("CX5677", AT_0700), Flight.key("UO677", AT_0700)));

    assertThat(merged).extracting(Flight::flightNumber).containsExactly("CX5677");
  }

  @Test
  void 결과는_수정할_수_없다() {
    List<Flight> merged = CodeshareMerger.merge(List.of(flight("KE1505", AT_0700)), Map.of());

    assertThatThrownBy(() -> merged.add(flight("X", AT_0700))).isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void 예정_시각이_다르면_다른_편이다() {
    List<Flight> flights = List.of(flight("BX8685", AT_0700), flight("LJ3743", AT_1900));

    List<Flight> merged = CodeshareMerger.merge(
        flights, Map.of(Flight.key("LJ3743", AT_0700), Flight.key("BX8685", AT_0700)));

    assertThat(merged).extracting(Flight::flightNumber).containsExactly("BX8685", "LJ3743");
    assertThat(merged.get(0).codeshareFlightNumbers()).isEmpty();
  }
}
