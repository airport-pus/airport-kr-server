package com.airportkr.domain.flight.presentation.dto;

import com.airportkr.domain.airport.domain.Terminal;
import com.airportkr.domain.flight.domain.Flight;
import com.airportkr.domain.flight.domain.FlightStatus;
import com.airportkr.domain.flight.presentation.dto.value.LineType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "항공편 응답 DTO")
public record FlightResponse(
    @Schema(description = "편명 (운항사 기준)", example = "BX8685") String flightNumber,
    @Schema(description = "코드쉐어 편명", example = "[\"LJ3743\", \"OZ8105\"]") List<String> codeshareFlightNumbers,
    @Schema(description = "항공사", example = "에어부산") String airline,
    @Schema(description = "국내선 / 국제선", example = "DOMESTIC") LineType line,
    @Schema(description = "출발 공항") Place origin,
    @Schema(description = "도착 공항") Place destination,
    @Schema(description = "예정 시각", example = "2026-12-01T15:00:00") LocalDateTime scheduledAt,
    @Schema(description = "변경 시각", example = "2026-12-01T15:10:00") LocalDateTime estimatedAt,
    @Schema(description = "운항상태", example = "DELAYED") FlightStatus status,
    @Schema(description = "운항상태 이름 (화면 표시용, 공항과 상관없이 같은 이름)", example = "지연") String statusLabel,
    @Schema(description = "공항이 보낸 운항상태 원문 (없으면 null)", example = "지연") String statusText,
    @Schema(description = "게이트", example = "3") String gate,
    @Schema(description = "터미널 (인천만)", example = "T1") Terminal terminal
) {

  @Schema(name = "FlightPlace", description = "공항")
  public record Place(
      @Schema(description = "공항 코드", example = "PUS") String code,
      @Schema(description = "공항 이름", example = "부산/김해") String name
  ) {
  }

  public static FlightResponse from(Flight flight) {
    FlightStatus status = FlightStatus.from(flight.statusLabel());
    String statusText = flight.statusLabel() == null || flight.statusLabel().isBlank() ? null : flight.statusLabel().strip();
    return new FlightResponse(
        flight.flightNumber(),
        flight.codeshareFlightNumbers(),
        flight.airline(),
        flight.line(),
        new Place(flight.originCode(), flight.originName()),
        new Place(flight.destinationCode(), flight.destinationName()),
        flight.scheduledAt(),
        flight.estimatedAt(),
        status,
        status.labelOf(flight.statusLabel()),
        statusText,
        flight.gate(),
        flight.terminal()
    );
  }
}
