package com.airportkr.domain.parking.service;

import com.airportkr.common.config.ParkingFeeProperties;
import com.airportkr.domain.airport.domain.Airport;
import com.airportkr.domain.airport.domain.Operator;
import com.airportkr.domain.parking.presentation.dto.ParkingLotListResponse;
import com.airportkr.domain.parking.presentation.dto.ParkingLotResponse;
import com.airportkr.domain.parking.presentation.dto.value.ParkingStatus;
import com.airportkr.domain.parking.service.dto.ParkingLotStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Slf4j
@Service
@RequiredArgsConstructor
public class ParkingLotService {

  private final ParkingFeeProperties parkingFeeProperties;
  private final KacParkingLotService kacParkingLotService;
  private final IiacParkingLotService iiacParkingLotService;

  // 대응표(parking-fees.yml lots) 순서로 내보내고, 대응표에 없는 주차장은 끝에 붙인다 (docs/design.md 5-4)
  public ParkingLotListResponse getParkingLots(String airportCode) {
    Airport airport = Airport.fromCode(airportCode);
    List<ParkingLotStatus> statuses = airport.getOperator() == Operator.IIAC
        ? iiacParkingLotService.getParkingLots()
        : kacParkingLotService.getParkingLots(airport);

    Map<String, ParkingLotStatus> bySourceName = new LinkedHashMap<>();
    statuses.forEach(status -> bySourceName.putIfAbsent(status.sourceName(), status));

    List<ParkingLotResponse> parkingLots = new ArrayList<>();
    parkingFeeProperties.getLots().stream()
        .filter(lot -> lot.getAirport() == airport)
        .forEach(lot -> {
          ParkingLotStatus status = bySourceName.remove(lot.getSourceName().trim());
          if (status != null) {
            parkingLots.add(toResponse(lot, status));
          }
        });
    bySourceName.values().forEach(status -> {
      log.warn("주차장 대응표에 없는 주차장입니다. [{}] {}", airport, status.sourceName());
      parkingLots.add(toResponse(null, status));
    });

    LocalDateTime updatedAt = statuses.stream()
        .map(ParkingLotStatus::updatedAt)
        .filter(Objects::nonNull)
        .max(Comparator.naturalOrder())
        .orElse(null);
    return new ParkingLotListResponse(airport.name(), updatedAt, parkingLots);
  }

  // 한국공항공사는 API의 상태를 쓰고, 인천(상태 없음)이나 알 수 없는 값이면 점유율로 정한다
  private static ParkingLotResponse toResponse(ParkingFeeProperties.Lot lot, ParkingLotStatus status) {
    int total = status.totalSpaces();
    int occupied = status.occupiedSpaces();
    double occupancyRate = Math.round(occupied * 1000.0 / total) / 10.0;
    ParkingStatus parkingStatus = ParkingStatus.fromLabel(status.sourceStatus())
        .orElseGet(() -> ParkingStatus.fromOccupancyRate(occupancyRate));

    return new ParkingLotResponse(
        lot == null ? null : lot.getId(),
        lot == null ? status.sourceName() : lot.getName(),
        lot == null ? null : lot.getTerminal(),
        lot == null ? null : lot.getFeeGroupId(),
        total,
        occupied,
        Math.max(0, total - occupied),
        occupancyRate,
        parkingStatus,
        parkingStatus.getLabel()
    );
  }
}
