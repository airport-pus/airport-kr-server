package com.airportkr.domain.parking.presentation.dto.value;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;

import java.util.Optional;

@Getter
@Schema(enumAsRef = true, description = """
      주차장 혼잡 상태

      - `SMOOTH`: 원활
      - `CONGESTED`: 혼잡
      - `FULL`: 만차""")
public enum ParkingStatus {

  SMOOTH("원활"),
  CONGESTED("혼잡"),
  FULL("만차");

  // 인천은 API에 상태가 없어 점유율로 정한다 (docs/design.md 5-4)
  private static final double CONGESTED_RATE = 90;
  private static final double FULL_RATE = 98;

  private final String label;

  ParkingStatus(String label) {
    this.label = label;
  }

  public static ParkingStatus fromOccupancyRate(double occupancyRate) {
    if (occupancyRate < CONGESTED_RATE) {
      return SMOOTH;
    }
    return occupancyRate < FULL_RATE ? CONGESTED : FULL;
  }

  // 한국공항공사 parkingCongestion (원활, 혼잡, 만차)
  public static Optional<ParkingStatus> fromLabel(String label) {
    if (label == null) {
      return Optional.empty();
    }
    String trimmed = label.trim();
    for (ParkingStatus status : values()) {
      if (status.label.equals(trimmed)) {
        return Optional.of(status);
      }
    }
    return Optional.empty();
  }
}
