package com.airportkr.domain.parking.service;

import com.airportkr.common.client.DataGoKrClient;
import com.airportkr.common.config.CacheConfig;
import com.airportkr.domain.parking.service.dto.IiacParkingInfo;
import com.airportkr.domain.parking.service.dto.ParkingLotStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Objects;

// 인천공항 주차장 현황 (docs/external-apis.md 3-2)
@Slf4j
@Service
@RequiredArgsConstructor
public class IiacParkingLotService {

  private static final String PATH = "/B551177/StatusOfParking/getTrackingParking";
  private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

  private final DataGoKrClient dataGoKrClient;

  @Cacheable(cacheNames = CacheConfig.PARKING_STATUS, key = "'ICN'", sync = true)
  public List<ParkingLotStatus> getParkingLots() {
    return dataGoKrClient.getAllItems(PATH, Map.of()).stream()
        .map(node -> dataGoKrClient.convert(node, IiacParkingInfo.class))
        .map(this::toStatus)
        .filter(Objects::nonNull)
        .toList();
  }

  // 전체 면수가 0인 구역은 미운영이라 뺀다
  private ParkingLotStatus toStatus(IiacParkingInfo info) {
    Integer occupied = parseCount(info.parking());
    Integer total = parseCount(info.parkingarea());
    if (info.floor() == null || occupied == null || total == null) {
      log.warn("인천 주차장 항목을 건너뜁니다: {}", info);
      return null;
    }
    if (total <= 0) {
      return null;
    }
    return new ParkingLotStatus(info.floor().trim(), occupied, total, null, parseUpdatedAt(info.datetm()));
  }

  // "320", "305.0"
  private Integer parseCount(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    try {
      return (int) Double.parseDouble(value.trim());
    } catch (NumberFormatException e) {
      return null;
    }
  }

  // "20261202223938.000"
  private LocalDateTime parseUpdatedAt(String datetm) {
    if (datetm == null || datetm.trim().length() < 14) {
      return null;
    }
    try {
      return LocalDateTime.parse(datetm.trim().substring(0, 14), DATE_TIME);
    } catch (DateTimeParseException e) {
      return null;
    }
  }
}
