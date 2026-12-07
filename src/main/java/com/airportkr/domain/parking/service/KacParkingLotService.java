package com.airportkr.domain.parking.service;

import com.airportkr.common.client.DataGoKrClient;
import com.airportkr.common.config.CacheConfig;
import com.airportkr.domain.airport.domain.Airport;
import com.airportkr.domain.parking.service.dto.KacParkingInfo;
import com.airportkr.domain.parking.service.dto.ParkingLotStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Objects;

// 김포·김해·제주 주차장 현황 (docs/external-apis.md 3-1)
@Slf4j
@Service
@RequiredArgsConstructor
public class KacParkingLotService {

  private static final String PATH = "/B551178/parking-congestion/info";

  private final DataGoKrClient dataGoKrClient;

  @Cacheable(cacheNames = CacheConfig.PARKING_STATUS, key = "#airport.name()", sync = true)
  public List<ParkingLotStatus> getParkingLots(Airport airport) {
    return dataGoKrClient.getAllItems(PATH, Map.of("schAirportCode", airport.name())).stream()
        .map(node -> dataGoKrClient.convert(node, KacParkingInfo.class))
        .map(this::toStatus)
        .filter(Objects::nonNull)
        .toList();
  }

  // 이름·대수가 없거나 전체 면수가 0이면 뺀다
  private ParkingLotStatus toStatus(KacParkingInfo info) {
    if (info.parkingAirportCodeName() == null || info.parkingOccupiedSpace() == null
        || info.parkingTotalSpace() == null || info.parkingTotalSpace() <= 0) {
      log.warn("한국공항공사 주차장 항목을 건너뜁니다: {}", info);
      return null;
    }
    return new ParkingLotStatus(
        info.parkingAirportCodeName().trim(),
        info.parkingOccupiedSpace().intValue(),
        info.parkingTotalSpace().intValue(),
        info.parkingCongestion(),
        parseUpdatedAt(info.sysGetdate(), info.sysGettime())
    );
  }

  // "2026-12-02" + "22:40:03"
  private LocalDateTime parseUpdatedAt(String date, String time) {
    if (date == null || time == null) {
      return null;
    }
    try {
      return LocalDate.parse(date.trim()).atTime(LocalTime.parse(time.trim()));
    } catch (DateTimeParseException e) {
      return null;
    }
  }
}
