package com.airportkr.domain.flight.service;

import com.airportkr.common.client.DataGoKrClient;
import com.airportkr.common.config.CacheConfig;
import com.airportkr.common.exception.ExternalApiException;
import com.airportkr.domain.airport.domain.Terminal;
import com.airportkr.domain.flight.domain.Flight;
import com.airportkr.domain.flight.presentation.dto.value.FlightType;
import com.airportkr.domain.flight.presentation.dto.value.LineType;
import com.airportkr.domain.flight.service.dto.FlightFetchResult;
import com.airportkr.domain.flight.service.dto.IiacFlightInfo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// 인천국제공항 항공편 (docs/external-apis.md 1-4)
@Slf4j
@Service
@RequiredArgsConstructor
public class IiacFlightService {

  private static final String T1_DEPARTURES = "/B551177/statusOfPaxFltDeOdpnT1/getPaxFltDeparturesDeOdpT1";
  private static final String T1_ARRIVALS = "/B551177/statusOfPaxFltDeOdpnT1/getPaxFltArrivalsDeOdpT1";
  private static final String T2_DEPARTURES = "/B551177/statusOfPaxFltDeOdpT2/getPaxFltDeparturesDeOdpT2";
  private static final String T2_ARRIVALS = "/B551177/statusOfPaxFltDeOdpT2/getPaxFltArrivalsDeOdpT2";
  private static final String INCHEON_CODE = "ICN";
  private static final String INCHEON_NAME = "인천";

  private final DataGoKrClient dataGoKrClient;

  @Cacheable(cacheNames = CacheConfig.FLIGHTS, key = "'ICN:' + #type + ':' + #date", sync = true)
  public FlightFetchResult getFlights(FlightType type, LocalDate date) {
    LocalDateTime fetchedAt = LocalDateTime.now();
    boolean departure = type == FlightType.DEPARTURE;

    TerminalResult t1 = fetchTerminal(departure ? T1_DEPARTURES : T1_ARRIVALS, date);
    TerminalResult t2 = fetchTerminal(departure ? T2_DEPARTURES : T2_ARRIVALS, date);

    if (t1.failed() && t2.failed()) {
      throw preferred(t1.error(), t2.error());
    }

    List<Flight> flights = new ArrayList<>();
    t1.items().forEach(info -> flights.add(toFlight(info, departure, Terminal.T1)));
    t2.items().forEach(info -> flights.add(toFlight(info, departure, Terminal.T2)));

    boolean partial = t1.error() != null || t2.error() != null;
    return new FlightFetchResult(CodeshareMerger.merge(flights, slaveToMaster(t1.items(), t2.items())), partial, fetchedAt);
  }

  // 기본 조회(변경 시각 날짜 기준, 전날 예정 편 포함)와 예정 기준 조회(searchdtCode=S, 자정 넘긴 지연 편 포함)를 합친다.
  private TerminalResult fetchTerminal(String path, LocalDate date) {
    String searchDate = date.format(FlightTimeParser.DATE);
    Map<String, IiacFlightInfo> byFid = new LinkedHashMap<>();
    ExternalApiException error = null;
    int failures = 0;

    for (Map<String, ?> params : List.of(
        Map.of("searchDate", searchDate),
        Map.of("searchDate", searchDate, "searchdtCode", "S"))) {
      try {
        dataGoKrClient.getAllItems(path, params).forEach(node -> {
          IiacFlightInfo info = dataGoKrClient.convert(node, IiacFlightInfo.class);
          byFid.putIfAbsent(uniqueKey(info), info);
        });
      } catch (ExternalApiException exception) {
        log.warn("인천 항공편 일부를 가져오지 못했습니다. [{}] {}", exception.getSource(), exception.getDetail());
        error = error == null ? exception : preferred(error, exception);
        failures++;
      }
    }
    return new TerminalResult(List.copyOf(byFid.values()), error, failures == 2);
  }

  private String uniqueKey(IiacFlightInfo info) {
    return info.fid() != null && !info.fid().isBlank()
        ? info.fid()
        : Flight.key(info.flightId(), FlightTimeParser.parseDateTime(info.scheduleDatetime()));
  }

  // 둘 다 실패하면 시간 초과를 먼저, 그다음 나중 오류(T2)를 알린다. T1은 미승인 403이 계속될 수 있다.
  private ExternalApiException preferred(ExternalApiException first, ExternalApiException second) {
    if (first.getStatus() == HttpStatus.GATEWAY_TIMEOUT) {
      return second.getStatus() == HttpStatus.GATEWAY_TIMEOUT ? second : first;
    }
    return second;
  }

  private Map<String, String> slaveToMaster(List<IiacFlightInfo> t1, List<IiacFlightInfo> t2) {
    Map<String, String> slaveToMaster = new HashMap<>();
    List<IiacFlightInfo> all = new ArrayList<>(t1);
    all.addAll(t2);
    for (IiacFlightInfo info : all) {
      if ("Slave".equals(info.codeshare()) && info.masterFlightId() != null && !info.masterFlightId().isBlank()) {
        LocalDateTime scheduledAt = FlightTimeParser.parseDateTime(info.scheduleDatetime());
        slaveToMaster.put(Flight.key(info.flightId(), scheduledAt), Flight.key(info.masterFlightId(), scheduledAt));
      }
    }
    return slaveToMaster;
  }

  private Flight toFlight(IiacFlightInfo info, boolean departure, Terminal terminal) {
    return new Flight(
        info.flightId(),
        List.of(),
        info.airline(),
        toLineType(info.typeOfFlight()),
        departure ? INCHEON_CODE : info.airportCode(),
        departure ? INCHEON_NAME : info.airport(),
        departure ? info.airportCode() : INCHEON_CODE,
        departure ? info.airport() : INCHEON_NAME,
        FlightTimeParser.parseDateTime(info.scheduleDatetime()),
        FlightTimeParser.parseDateTime(info.estimatedDatetime()),
        info.remark(),
        info.gateNumber(),
        terminal
    );
  }

  private LineType toLineType(String typeOfFlight) {
    if ("D".equals(typeOfFlight)) {
      return LineType.DOMESTIC;
    }
    if ("I".equals(typeOfFlight)) {
      return LineType.INTERNATIONAL;
    }
    return null;
  }

  private record TerminalResult(List<IiacFlightInfo> items, ExternalApiException error, boolean failed) {
  }
}
