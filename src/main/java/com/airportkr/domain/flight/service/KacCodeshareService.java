package com.airportkr.domain.flight.service;

import com.airportkr.common.client.DataGoKrClient;
import com.airportkr.common.config.CacheConfig;
import com.airportkr.domain.airport.domain.Airport;
import com.airportkr.domain.flight.domain.Flight;
import com.airportkr.domain.flight.presentation.dto.value.FlightType;
import com.airportkr.domain.flight.service.dto.KacFlightResult;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

// 한국공항공사 코드쉐어 대응표 (슬레이브 키 → 마스터 키)
@Service
@RequiredArgsConstructor
public class KacCodeshareService {

  private static final String DEPART_PATH = "/B551178/flight-status/depart";
  private static final String ARRIVAL_PATH = "/B551178/flight-status/arrival";

  private final DataGoKrClient dataGoKrClient;

  @Cacheable(cacheNames = CacheConfig.KAC_CODESHARE, key = "#airport.name() + ':' + #type + ':' + #date", sync = true)
  public Map<String, String> getSlaveToMaster(Airport airport, FlightType type, LocalDate date) {
    String path = type == FlightType.DEPARTURE ? DEPART_PATH : ARRIVAL_PATH;
    Map<String, String> slaveToMaster = new HashMap<>();

    dataGoKrClient.getAllItems(path, Map.of(
            "searchday", date.format(FlightTimeParser.DATE),
            "airport_code", airport.name()))
        .stream()
        .map(node -> dataGoKrClient.convert(node, KacFlightResult.class))
        .filter(result -> "Y".equals(result.codeshare()))
        // 마스터 행도 codeshare=Y 이고 masterflightid 가 자기 편명이다
        .filter(result -> result.masterflightid() != null && !result.masterflightid().isBlank())
        .filter(result -> !result.masterflightid().equals(result.flightid()))
        .forEach(result -> {
          LocalDateTime scheduledAt = FlightTimeParser.parseDateTime(result.scheduledatetime());
          slaveToMaster.put(Flight.key(result.flightid(), scheduledAt), Flight.key(result.masterflightid(), scheduledAt));
        });
    return slaveToMaster;
  }
}
