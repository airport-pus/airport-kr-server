package com.airportkr.domain.flight.service;

import com.airportkr.domain.airport.domain.Airport;
import com.airportkr.domain.airport.domain.Operator;
import com.airportkr.domain.airport.domain.Terminal;
import com.airportkr.domain.flight.domain.Flight;
import com.airportkr.domain.flight.presentation.dto.FlightListResponse;
import com.airportkr.domain.flight.presentation.dto.FlightResponse;
import com.airportkr.domain.flight.presentation.dto.value.FlightType;
import com.airportkr.domain.flight.presentation.dto.value.LineType;
import com.airportkr.domain.flight.service.dto.FlightFetchResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class FlightService {

  private static final long DEFAULT_LOOKBACK_MINUTES = 30;

  private final KacFlightService kacFlightService;
  private final IiacFlightService iiacFlightService;

  public FlightListResponse getFlights(String airportCode, FlightType type, LineType line, Terminal terminal,
                                       String flightNumber, LocalTime from) {
    Airport airport = Airport.fromCode(airportCode);
    LocalDateTime now = LocalDateTime.now();
    LocalDate today = now.toLocalDate();

    FlightFetchResult result = airport.getOperator() == Operator.IIAC
        ? iiacFlightService.getFlights(type, today)
        : kacFlightService.getFlights(airport, type, today);

    boolean applyTerminal = !airport.getTerminals().isEmpty();
    List<FlightResponse> flights = filterAndSort(result.flights(), line, terminal, applyTerminal, flightNumber, from, now)
        .stream()
        .map(FlightResponse::from)
        .toList();

    return new FlightListResponse(airport.name(), type, result.fetchedAt(), result.partial(), flights);
  }

  // 필터 규칙은 docs/design.md 5-2
  static List<Flight> filterAndSort(List<Flight> flights, LineType line, Terminal terminal, boolean applyTerminal,
                                    String flightNumber, LocalTime from, LocalDateTime now) {
    boolean searchByNumber = flightNumber != null && !flightNumber.isBlank();
    boolean applyTime = !searchByNumber || from != null;
    LocalDateTime threshold = from != null
        ? now.toLocalDate().atTime(from)
        : now.minusMinutes(DEFAULT_LOOKBACK_MINUTES);

    return flights.stream()
        .filter(flight -> line == null || flight.line() == line)
        .filter(flight -> !applyTerminal || terminal == null || flight.terminal() == terminal)
        .filter(flight -> !searchByNumber || matchesNumber(flight, normalizeNumber(flightNumber)))
        .filter(flight -> !applyTime || (flight.effectiveAt() != null && !flight.effectiveAt().isBefore(threshold)))
        .sorted(Comparator.comparing(Flight::effectiveAt, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(Flight::flightNumber, Comparator.nullsLast(Comparator.naturalOrder())))
        .toList();
  }

  private static boolean matchesNumber(Flight flight, String flightNumber) {
    return flightNumber.equalsIgnoreCase(normalizeNumber(flight.flightNumber()))
        || flight.codeshareFlightNumbers().stream()
        .anyMatch(codeshare -> flightNumber.equalsIgnoreCase(normalizeNumber(codeshare)));
  }

  // "KE 1505" 처럼 띄어 써도 찾도록 공백을 뺀다
  private static String normalizeNumber(String flightNumber) {
    return flightNumber == null ? "" : flightNumber.replaceAll("\\s+", "");
  }
}
