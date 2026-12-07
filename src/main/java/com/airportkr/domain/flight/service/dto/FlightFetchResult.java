package com.airportkr.domain.flight.service.dto;

import com.airportkr.domain.flight.domain.Flight;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

// 운영기관별 서비스가 돌려주는 오늘 전체 목록 (코드쉐어 묶음 완료)
public record FlightFetchResult(
    List<Flight> flights,
    boolean partial,
    LocalDateTime fetchedAt
) {

  // 응답의 다른 시각과 같은 형식(초 단위)으로 내보낸다
  public FlightFetchResult {
    fetchedAt = fetchedAt == null ? null : fetchedAt.truncatedTo(ChronoUnit.SECONDS);
  }
}
