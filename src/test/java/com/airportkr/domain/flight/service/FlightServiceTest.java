package com.airportkr.domain.flight.service;

import com.airportkr.domain.airport.domain.Airport;
import com.airportkr.domain.airport.domain.Terminal;
import com.airportkr.domain.airport.exception.AirportNotFoundException;
import com.airportkr.domain.flight.domain.Flight;
import com.airportkr.domain.flight.presentation.dto.FlightListResponse;
import com.airportkr.domain.flight.presentation.dto.value.FlightType;
import com.airportkr.domain.flight.presentation.dto.value.LineType;
import com.airportkr.domain.flight.service.dto.FlightFetchResult;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class FlightServiceTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 14, 0);

  private static Flight flight(String flightNumber, LocalDateTime scheduledAt, LocalDateTime estimatedAt) {
    return flight(flightNumber, scheduledAt, estimatedAt, LineType.DOMESTIC, null, List.of());
  }

  private static Flight flight(String flightNumber, LocalDateTime scheduledAt, LocalDateTime estimatedAt,
                               LineType line, Terminal terminal, List<String> codeshares) {
    return new Flight(flightNumber, codeshares, "항공사", line, "PUS", "부산/김해", "GMP", "서울/김포",
        scheduledAt, estimatedAt, "", "1", terminal);
  }

  private static LocalDateTime at(int hour, int minute) {
    return LocalDateTime.of(2026, 12, 1, hour, minute);
  }

  private static List<String> numbers(List<Flight> flights) {
    return flights.stream().map(Flight::flightNumber).toList();
  }

  @Test
  void 기본은_지금_30분_전_이후() {
    List<Flight> flights = List.of(flight("A", at(13, 20), null), flight("B", at(13, 30), null), flight("C", at(15, 0), null));

    assertThat(numbers(FlightService.filterAndSort(flights, null, null, false, null, null, NOW)))
        .containsExactly("B", "C");
  }

  @Test
  void from을_주면_그_시각_이후() {
    List<Flight> flights = List.of(flight("A", at(15, 0), null), flight("B", at(16, 0), null));

    assertThat(numbers(FlightService.filterAndSort(flights, null, null, false, null, LocalTime.of(16, 0), NOW)))
        .containsExactly("B");
  }

  @Test
  void 변경시각_기준으로_거른다() {
    List<Flight> flights = List.of(flight("A", at(13, 0), at(14, 10)));

    assertThat(numbers(FlightService.filterAndSort(flights, null, null, false, null, null, NOW)))
        .containsExactly("A");
  }

  @Test
  void 편명_검색은_코드쉐어도_찾고_시간필터를_끈다() {
    List<Flight> flights = List.of(
        flight("BX8685", at(11, 0), null, LineType.DOMESTIC, null, List.of("LJ3743", "OZ8105")),
        flight("KE1505", at(15, 0), null));

    assertThat(numbers(FlightService.filterAndSort(flights, null, null, false, "oz8105", null, NOW)))
        .containsExactly("BX8685");
    assertThat(numbers(FlightService.filterAndSort(flights, null, null, false, "bx8685", null, NOW)))
        .containsExactly("BX8685");
  }

  @Test
  void 편명_검색은_띄어쓰기를_무시한다() {
    List<Flight> flights = List.of(flight("KE1505", at(15, 0), null));

    assertThat(numbers(FlightService.filterAndSort(flights, null, null, false, " ke 1505 ", null, NOW)))
        .containsExactly("KE1505");
  }

  @Test
  void 편명_검색에_from을_주면_시간필터를_적용한다() {
    List<Flight> flights = List.of(flight("BX8685", at(11, 0), null));

    assertThat(FlightService.filterAndSort(flights, null, null, false, "BX8685", LocalTime.of(12, 0), NOW)).isEmpty();
  }

  @Test
  void 국내선_국제선으로_거른다() {
    List<Flight> flights = List.of(
        flight("D1", at(15, 0), null, LineType.DOMESTIC, null, List.of()),
        flight("I1", at(15, 0), null, LineType.INTERNATIONAL, null, List.of()));

    assertThat(numbers(FlightService.filterAndSort(flights, LineType.INTERNATIONAL, null, false, null, null, NOW)))
        .containsExactly("I1");
  }

  @Test
  void 터미널은_인천만_적용() {
    List<Flight> flights = List.of(
        flight("T1A", at(15, 0), null, LineType.INTERNATIONAL, Terminal.T1, List.of()),
        flight("T2A", at(15, 0), null, LineType.INTERNATIONAL, Terminal.T2, List.of()));

    assertThat(numbers(FlightService.filterAndSort(flights, null, Terminal.T1, false, null, null, NOW)))
        .containsExactly("T1A", "T2A");
    assertThat(numbers(FlightService.filterAndSort(flights, null, Terminal.T1, true, null, null, NOW)))
        .containsExactly("T1A");
  }

  @Test
  void 자정_직후에는_전날_편도_보인다() {
    LocalDateTime justAfterMidnight = LocalDateTime.of(2026, 12, 1, 0, 10);
    List<Flight> flights = List.of(flight("LJ384", LocalDateTime.of(2026, 11, 30, 23, 50), LocalDateTime.of(2026, 12, 1, 0, 0)));

    assertThat(numbers(FlightService.filterAndSort(flights, null, null, false, null, null, justAfterMidnight)))
        .containsExactly("LJ384");
  }

  @Test
  void 변경시각_순으로_정렬하고_같으면_편명순() {
    List<Flight> flights = List.of(
        flight("C", at(15, 0), null), flight("B", at(14, 0), at(15, 0)), flight("A", at(14, 30), null));

    assertThat(numbers(FlightService.filterAndSort(flights, null, null, false, null, null, NOW)))
        .containsExactly("A", "B", "C");
  }

  @Test
  void 운영기관으로_서비스를_고른다() {
    KacFlightService kacFlightService = mock(KacFlightService.class);
    IiacFlightService iiacFlightService = mock(IiacFlightService.class);
    FlightService flightService = new FlightService(kacFlightService, iiacFlightService);
    LocalDateTime fetchedAt = LocalDateTime.of(2026, 12, 1, 9, 0);
    FlightFetchResult result = new FlightFetchResult(List.of(), true, fetchedAt);
    when(kacFlightService.getFlights(eq(Airport.PUS), eq(FlightType.DEPARTURE), any(LocalDate.class))).thenReturn(result);

    FlightListResponse response = flightService.getFlights("pus", FlightType.DEPARTURE, null, null, null, null);

    assertThat(response.airport()).isEqualTo("PUS");
    assertThat(response.type()).isEqualTo(FlightType.DEPARTURE);
    assertThat(response.partial()).isTrue();
    assertThat(response.updatedAt()).isEqualTo(fetchedAt);
    verifyNoInteractions(iiacFlightService);
  }

  @Test
  void 인천은_인천_서비스를_쓴다() {
    KacFlightService kacFlightService = mock(KacFlightService.class);
    IiacFlightService iiacFlightService = mock(IiacFlightService.class);
    FlightService flightService = new FlightService(kacFlightService, iiacFlightService);
    when(iiacFlightService.getFlights(eq(FlightType.ARRIVAL), any(LocalDate.class)))
        .thenReturn(new FlightFetchResult(List.of(), false, NOW));

    FlightListResponse response = flightService.getFlights("ICN", FlightType.ARRIVAL, null, null, null, null);

    assertThat(response.airport()).isEqualTo("ICN");
    verifyNoInteractions(kacFlightService);
  }

  @Test
  void 지원하지_않는_공항은_AirportNotFoundException() {
    FlightService flightService = new FlightService(mock(KacFlightService.class), mock(IiacFlightService.class));

    assertThatThrownBy(() -> flightService.getFlights("TAE", FlightType.DEPARTURE, null, null, null, null))
        .isInstanceOf(AirportNotFoundException.class);
  }
}
