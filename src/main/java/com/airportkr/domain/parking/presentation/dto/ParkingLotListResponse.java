package com.airportkr.domain.parking.presentation.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "주차장 현황 목록 응답 DTO")
public record ParkingLotListResponse(
    @Schema(description = "공항 코드", example = "GMP") String airport,
    @Schema(description = "원본 데이터 기준 시각 (주차장 중 가장 최근, 없으면 null)", example = "2026-12-01T14:30:03") LocalDateTime updatedAt,
    @Schema(description = "주차장 목록") List<ParkingLotResponse> parkingLots
) {
}
