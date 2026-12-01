package com.airportkr.domain.flight.service;

import com.airportkr.common.client.DataGoKrClient;
import com.airportkr.common.config.CacheConfig;
import com.airportkr.common.exception.ExternalApiException;
import com.airportkr.domain.airport.domain.Airport;
import com.airportkr.domain.flight.domain.Flight;
import com.airportkr.domain.flight.presentation.dto.value.FlightType;
import com.airportkr.domain.flight.presentation.dto.value.LineType;
import com.airportkr.domain.flight.service.dto.FlightFetchResult;
import com.airportkr.domain.flight.service.dto.KacFlightInfo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

// 한국공항공사(김포·김해·제주) 항공편 (docs/external-apis.md 1-3)
@Slf4j
@Service
@RequiredArgsConstructor
public class KacFlightService {

  private static final String INFO_PATH = "/B551178/flight-status/info";

  private final DataGoKrClient dataGoKrClient;
  private final KacCodeshareService kacCodeshareService;

  @Cacheable(cacheNames = CacheConfig.FLIGHTS, key = "#airport.name() + ':' + #type + ':' + #date", sync = true)
  public FlightFetchResult getFlights(Airport airport, FlightType type, LocalDate date) {
    LocalDateTime fetchedAt = LocalDateTime.now();

    List<Flight> flights = dataGoKrClient.getAllItems(INFO_PATH, Map.of(
            "schAirCode", airport.name(),
            "schIOType", type == FlightType.DEPARTURE ? "O" : "I"))
        .stream()
        .map(node -> dataGoKrClient.convert(node, KacFlightInfo.class))
        .map(info -> toFlight(info, type, date))
        .filter(Objects::nonNull)
        // /info 가 같은 행을 두 번 보내는 경우가 있어 편명@예정시각으로 하나만 남긴다
        .collect(Collectors.toMap(Flight::key, flight -> flight, (first, duplicate) -> first, LinkedHashMap::new))
        .values()
        .stream()
        .toList();

    try {
      Map<String, String> slaveToMaster = kacCodeshareService.getSlaveToMaster(airport, type, date);
      return new FlightFetchResult(CodeshareMerger.merge(flights, slaveToMaster), false, fetchedAt);
    } catch (ExternalApiException exception) {
      log.warn("코드쉐어 대응표를 가져오지 못해 묶지 않고 돌려줍니다. [{}] {}", exception.getSource(), exception.getDetail());
      return new FlightFetchResult(flights, true, fetchedAt);
    }
  }

  private Flight toFlight(KacFlightInfo info, FlightType type, LocalDate date) {
    LocalDateTime scheduledAt = FlightTimeParser.atTime(date, info.std());
    if (scheduledAt == null) {
      log.warn("예정 시각을 읽지 못한 편을 건너뜁니다: {} std={}", info.airFln(), info.std());
      return null;
    }

    LocalDateTime estimatedAt = FlightTimeParser.atTime(date, info.etd());
    // /info 에는 시각만 있어서 날짜를 추정한다. 예정과 12시간 넘게 차이 나면 자정을 넘긴 것으로 본다.
    if (estimatedAt != null && estimatedAt.isBefore(scheduledAt.minusHours(12))) {
      estimatedAt = estimatedAt.plusDays(1);
    } else if (estimatedAt != null && estimatedAt.isAfter(scheduledAt.plusHours(12))) {
      estimatedAt = estimatedAt.minusDays(1);
    }

    boolean departure = type == FlightType.DEPARTURE;
    return new Flight(
        info.airFln(),
        List.of(),
        info.airlineKorean(),
        toLineType(info.line()),
        departure ? info.airport() : info.city(),
        info.boardingKor(),
        departure ? info.city() : info.airport(),
        info.arrivedKor(),
        scheduledAt,
        estimatedAt,
        info.rmkKor(),
        info.gate(),
        null
    );
  }

  private LineType toLineType(String line) {
    if ("국내".equals(line)) {
      return LineType.DOMESTIC;
    }
    if ("국제".equals(line)) {
      return LineType.INTERNATIONAL;
    }
    return null;
  }
}
