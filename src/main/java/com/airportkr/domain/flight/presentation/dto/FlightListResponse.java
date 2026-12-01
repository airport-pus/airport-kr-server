package com.airportkr.domain.flight.presentation.dto;

import com.airportkr.domain.flight.presentation.dto.value.FlightType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "항공편 목록 응답 DTO")
public record FlightListResponse(
    @Schema(description = "공항 코드", example = "PUS") String airport,
    @Schema(description = "출발 / 도착", example = "DEPARTURE") FlightType type,
    @Schema(description = "데이터를 가져온 시각", example = "2026-12-01T14:30:12") LocalDateTime updatedAt,
    @Schema(description = "데이터 출처 일부가 실패했는지 (예: 인천 T1 실패)", example = "false") boolean partial,
    @Schema(description = "항공편 목록") List<FlightResponse> flights
) {
}
