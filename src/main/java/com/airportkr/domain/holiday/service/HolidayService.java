package com.airportkr.domain.holiday.service;

import com.airportkr.common.client.DataGoKrClient;
import com.airportkr.common.config.CacheConfig;
import com.airportkr.common.exception.ExternalApiException;
import com.airportkr.domain.holiday.service.dto.HolidayInfo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

// 법정공휴일 (docs/external-apis.md 6). 연도별 24시간 캐시.
// 실패하면: 전에 받은 값이 있으면 그 값을 쓰고, 없으면 ExternalApiException (판단은 호출하는 쪽).
// 실패 후 5분 동안은 다시 부르지 않는다 (장애 중 요청마다 타임아웃·재시도를 기다리지 않게).
@Slf4j
@Service
@RequiredArgsConstructor
public class HolidayService {

  private static final String PATH = "/B090041/openapi/service/SpcdeInfoService/getRestDeInfo";
  private static final DateTimeFormatter LOCDATE = DateTimeFormatter.ofPattern("yyyyMMdd");
  private static final long RETRY_AFTER_FAILURE_NANOS = Duration.ofMinutes(5).toNanos();

  private final DataGoKrClient dataGoKrClient;

  private final Map<Integer, Set<LocalDate>> lastKnown = new ConcurrentHashMap<>();
  private final Map<Integer, Failure> failures = new ConcurrentHashMap<>();

  @Cacheable(cacheNames = CacheConfig.HOLIDAYS, key = "#year", sync = true)
  public Set<LocalDate> getHolidays(int year) {
    Failure failure = failures.get(year);
    if (failure != null && System.nanoTime() - failure.failedAt() < RETRY_AFTER_FAILURE_NANOS) {
      return lastKnownOrThrow(year, failure.exception());
    }

    try {
      Set<LocalDate> holidays = fetch(year);
      lastKnown.put(year, holidays);
      failures.remove(year);
      return holidays;
    } catch (ExternalApiException exception) {
      failures.put(year, new Failure(System.nanoTime(), exception));
      return lastKnownOrThrow(year, exception);
    }
  }

  private Set<LocalDate> fetch(int year) {
    try {
      return dataGoKrClient.getAllItems(PATH, Map.of("solYear", year, "_type", "json"))
          .stream()
          .map(node -> dataGoKrClient.convert(node, HolidayInfo.class))
          .filter(info -> "Y".equals(info.isHoliday()))
          .map(info -> LocalDate.parse(info.locdate(), LOCDATE))
          .collect(Collectors.toUnmodifiableSet());
    } catch (ExternalApiException exception) {
      throw exception;
    } catch (RuntimeException exception) {
      throw new ExternalApiException(PATH, "공휴일 응답을 읽지 못했습니다: " + exception.getMessage());
    }
  }

  private Set<LocalDate> lastKnownOrThrow(int year, ExternalApiException exception) {
    Set<LocalDate> known = lastKnown.get(year);
    if (known == null) {
      throw exception;
    }
    log.warn("공휴일을 새로 가져오지 못해 전에 받은 {}년 값을 씁니다. [{}] {}", year, exception.getSource(), exception.getDetail());
    return known;
  }

  private record Failure(long failedAt, ExternalApiException exception) {
  }
}
