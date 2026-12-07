package com.airportkr.domain.parking.presentation.dto;

import com.airportkr.domain.airport.domain.Terminal;
import com.airportkr.domain.parking.presentation.dto.value.ParkingStatus;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "주차장 현황 응답 DTO")
public record ParkingLotResponse(
    @Schema(description = "주차장 ID (대응표에 없는 새 주차장이면 null)", example = "GMP-DOM1") String id,
    @Schema(description = "주차장 이름", example = "국내선 제1주차장") String name,
    @Schema(description = "터미널 (인천만, 그 밖에는 null)", example = "T1") Terminal terminal,
    @Schema(description = "요금표 ID (요금 계산 요청에 사용, 대응표에 없으면 null)", example = "GMP-DOMESTIC") String feeGroupId,
    @Schema(description = "전체 면수", example = "2279") int totalSpaces,
    @Schema(description = "주차된 대수", example = "1712") int occupiedSpaces,
    @Schema(description = "남은 면수 (주차 대수가 더 많으면 0)", example = "567") int availableSpaces,
    @Schema(description = "점유율 (%, 소수 첫째 자리, 100을 넘을 수 있음)", example = "75.1") double occupancyRate,
    @Schema(description = "혼잡 상태", example = "SMOOTH") ParkingStatus status,
    @Schema(description = "혼잡 상태 이름", example = "원활") String statusLabel
) {
}
