package com.airportkr.domain.congestion.service;

import com.airportkr.common.client.DataGoKrClient;
import com.airportkr.common.config.CacheConfig;
import com.airportkr.domain.airport.domain.Airport;
import com.airportkr.domain.congestion.presentation.dto.CongestionResponse;
import com.airportkr.domain.congestion.presentation.dto.value.CongestionLevel;
import com.airportkr.domain.congestion.service.dto.KacCongestionInfo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

// 김포·김해·제주 출국장 혼잡도 (docs/external-apis.md 2-1). 국내선 출국장 1곳을 수속 단계 3개로 나눈 값
@Slf4j
@Service
@RequiredArgsConstructor
public class KacCongestionService {

  private static final String PATH = "/B551178/airport-congestion/v1";
  // 처리 시각(HH:mm)이 지금보다 이만큼 넘게 늦으면 전날 값으로 본다 (자정 직후)
  private static final long FUTURE_TOLERANCE_MINUTES = 10;

  private final DataGoKrClient dataGoKrClient;

  // 공항 파라미터가 없어 한 번 호출로 김포·김해·제주(대구·청주 포함)가 함께 온다
  @Cacheable(cacheNames = CacheConfig.CONGESTION, key = "'KAC'", sync = true)
  public List<KacCongestionInfo> getAllAirports() {
    return dataGoKrClient.getAllItems(PATH, Map.of()).stream()
        .map(node -> dataGoKrClient.convert(node, KacCongestionInfo.class))
        .toList();
  }

  // 공항 행이 없으면 데이터 없음(레벨 0, 출국장 없음)으로 돌려준다
  static CongestionResponse toResponse(Airport airport, List<KacCongestionInfo> infos, LocalDateTime now) {
    KacCongestionInfo info = infos.stream()
        .filter(item -> item.airportCode() != null && airport.name().equalsIgnoreCase(item.airportCode().trim()))
        .findFirst()
        .orElse(null);
    if (info == null) {
      log.warn("한국공항공사 혼잡도에 {} 공항 데이터가 없습니다.", airport);
      return new CongestionResponse(airport.name(), null, false,
          CongestionResponse.Overall.of(CongestionLevel.CLOSED, null), List.of(), List.of());
    }

    CongestionLevel overallLevel = CongestionLevel.fromLevel(info.overallLevel());
    List<CongestionResponse.Stage> stages = List.of(
        CongestionResponse.Stage.of("SECTION_1", "체크인 → 신분확인", CongestionLevel.fromLevel(info.sectionALevel())),
        CongestionResponse.Stage.of("SECTION_2", "신분확인 → 보안검색", CongestionLevel.fromLevel(info.sectionBLevel())),
        CongestionResponse.Stage.of("SECTION_3", "보안검색 → 탑승", CongestionLevel.fromLevel(info.sectionCLevel())));
    CongestionResponse.DepartureHall hall = new CongestionResponse.DepartureHall(
        airport.name() + "-DOMESTIC", "국내선 출국장", null, overallLevel.getLevel(), overallLevel.getLabel(),
        null, null, null, stages);

    return new CongestionResponse(
        airport.name(),
        parseProcessedAt(info.processedAt(), now),
        false,
        CongestionResponse.Overall.of(overallLevel, null),
        List.of(),
        List.of(hall)
    );
  }

  // "20:55" 에 오늘 날짜를 붙인다
  static LocalDateTime parseProcessedAt(String hhmm, LocalDateTime now) {
    if (hhmm == null || hhmm.isBlank()) {
      return null;
    }
    try {
      LocalDateTime processedAt = now.toLocalDate().atTime(LocalTime.parse(hhmm.trim()));
      return processedAt.isAfter(now.plusMinutes(FUTURE_TOLERANCE_MINUTES)) ? processedAt.minusDays(1) : processedAt;
    } catch (DateTimeParseException e) {
      return null;
    }
  }
}
