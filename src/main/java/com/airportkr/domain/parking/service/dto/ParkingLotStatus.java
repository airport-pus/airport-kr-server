package com.airportkr.domain.parking.service.dto;

import java.time.LocalDateTime;

// 운영기관별 서비스가 돌려주는 주차장 한 곳의 현황 (sourceStatus 는 한국공항공사만, 인천은 null)
public record ParkingLotStatus(
    String sourceName,
    int occupiedSpaces,
    int totalSpaces,
    String sourceStatus,
    LocalDateTime updatedAt
) {
}
