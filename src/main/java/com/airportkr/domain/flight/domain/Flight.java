package com.airportkr.domain.flight.domain;

import com.airportkr.domain.airport.domain.Terminal;
import com.airportkr.domain.flight.presentation.dto.value.LineType;

import java.time.LocalDateTime;
import java.util.List;

public record Flight(
    String flightNumber,
    List<String> codeshareFlightNumbers,
    String airline,
    LineType line,
    String originCode,
    String originName,
    String destinationCode,
    String destinationName,
    LocalDateTime scheduledAt,
    LocalDateTime estimatedAt,
    String statusLabel,
    String gate,
    Terminal terminal
) {

  public Flight {
    codeshareFlightNumbers = codeshareFlightNumbers == null ? List.of() : List.copyOf(codeshareFlightNumbers);
  }

  // 변경 시각이 있으면 변경 시각, 없으면 예정 시각
  public LocalDateTime effectiveAt() {
    return estimatedAt != null ? estimatedAt : scheduledAt;
  }

  // 코드쉐어 매칭용 키 (편명@예정시각)
  public String key() {
    return key(flightNumber, scheduledAt);
  }

  public static String key(String flightNumber, LocalDateTime scheduledAt) {
    return flightNumber + "@" + scheduledAt;
  }

  public Flight withCodeshares(List<String> codeshareFlightNumbers) {
    return new Flight(flightNumber, codeshareFlightNumbers, airline, line, originCode, originName,
        destinationCode, destinationName, scheduledAt, estimatedAt, statusLabel, gate, terminal);
  }
}
