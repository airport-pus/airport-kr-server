package com.airportkr.domain.congestion.service;

import com.airportkr.common.client.DataGoKrClient;
import com.airportkr.common.config.CacheConfig;
import com.airportkr.common.exception.ExternalApiException;
import com.airportkr.domain.airport.domain.Airport;
import com.airportkr.domain.airport.domain.Terminal;
import com.airportkr.domain.congestion.presentation.dto.CongestionResponse;
import com.airportkr.domain.congestion.presentation.dto.value.CongestionLevel;
import com.airportkr.domain.congestion.service.dto.IiacCongestionInfo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// 인천공항 출국장 혼잡도 (docs/external-apis.md 2-2)
@Slf4j
@Service
@RequiredArgsConstructor
public class IiacCongestionService {

  private static final String T1_PATH = "/B551177/statusOfDepartureCongestion/getDepartureCongestion";
  private static final String T2_PATH = "/B551177/statusOfDepartureCongestionT2/getDepartureCongestionT2";
  private static final DateTimeFormatter OCCUR_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
  private static final Pattern GATE_ID = Pattern.compile("DG(\\d+)_([A-Z])");
  private static final Pattern OPERATING_TIME = Pattern.compile("(\\d{1,2}):(\\d{2})\\s*~\\s*(\\d{1,2}):(\\d{2})");

  private final DataGoKrClient dataGoKrClient;

  // T1·T2 중 하나만 실패하면 남은 쪽만 돌려주고 partial, 둘 다 실패하면 예외
  @Cacheable(cacheNames = CacheConfig.CONGESTION, key = "'ICN'", sync = true)
  public CongestionResponse getCongestion() {
    TerminalResult t1 = fetch(T1_PATH);
    TerminalResult t2 = fetch(T2_PATH);
    if (t1.error() != null && t2.error() != null) {
      throw preferred(t1.error(), t2.error());
    }
    return toResponse(t1.items(), t2.items(), LocalTime.now());
  }

  private TerminalResult fetch(String path) {
    try {
      List<IiacCongestionInfo> items = dataGoKrClient.getAllItems(path, Map.of()).stream()
          .map(node -> dataGoKrClient.convert(node, IiacCongestionInfo.class))
          .toList();
      return new TerminalResult(items, null);
    } catch (ExternalApiException exception) {
      log.warn("인천 출국장 혼잡도 일부를 가져오지 못했습니다. [{}] {}", exception.getSource(), exception.getDetail());
      return new TerminalResult(null, exception);
    }
  }

  // 시간 초과를 먼저, 그다음 나중 오류(T2)를 알린다
  private ExternalApiException preferred(ExternalApiException first, ExternalApiException second) {
    if (first.getStatus() == HttpStatus.GATEWAY_TIMEOUT) {
      return second.getStatus() == HttpStatus.GATEWAY_TIMEOUT ? second : first;
    }
    return second;
  }

  // 실패한 터미널은 null. 터미널 레벨은 운영 중인 출국장 평균, 공항 전체는 두 터미널 중 높은 레벨 (docs/design.md 5-3)
  static CongestionResponse toResponse(List<IiacCongestionInfo> t1, List<IiacCongestionInfo> t2, LocalTime now) {
    List<CongestionResponse.DepartureHall> halls = new ArrayList<>();
    List<CongestionResponse.TerminalCongestion> terminals = new ArrayList<>();
    List<IiacCongestionInfo> all = new ArrayList<>();

    for (Map.Entry<Terminal, List<IiacCongestionInfo>> entry : terminalEntries(t1, t2)) {
      List<CongestionResponse.DepartureHall> terminalHalls = entry.getValue().stream()
          .filter(info -> info.gateId() != null && !info.gateId().isBlank())
          .map(info -> toHall(entry.getKey(), info, now))
          .toList();
      halls.addAll(terminalHalls);
      terminals.add(summarize(entry.getKey(), terminalHalls));
      all.addAll(entry.getValue());
    }

    CongestionResponse.Overall overall = terminals.stream()
        .max(Comparator.comparingInt(CongestionResponse.TerminalCongestion::level)
            .thenComparing(CongestionResponse.TerminalCongestion::waitMinutes, Comparator.nullsFirst(Comparator.naturalOrder())))
        .map(terminal -> new CongestionResponse.Overall(terminal.level(), terminal.label(), terminal.waitMinutes()))
        .orElse(CongestionResponse.Overall.of(CongestionLevel.CLOSED, null));

    LocalDateTime updatedAt = all.stream()
        .map(info -> parseOccurTime(info.occurtime()))
        .filter(Objects::nonNull)
        .max(Comparator.naturalOrder())
        .orElse(null);

    return new CongestionResponse(Airport.ICN.name(), updatedAt, t1 == null || t2 == null, overall, terminals, halls);
  }

  private static List<Map.Entry<Terminal, List<IiacCongestionInfo>>> terminalEntries(List<IiacCongestionInfo> t1,
                                                                                     List<IiacCongestionInfo> t2) {
    List<Map.Entry<Terminal, List<IiacCongestionInfo>>> entries = new ArrayList<>();
    if (t1 != null) {
      entries.add(Map.entry(Terminal.T1, t1));
    }
    if (t2 != null) {
      entries.add(Map.entry(Terminal.T2, t2));
    }
    return entries;
  }

  // 운영시간 밖이거나 운영시간·대기시간이 비어 있으면 미운영. 운영이 끝난 출국장도 대기시간 값이 계속 온다.
  private static CongestionResponse.DepartureHall toHall(Terminal terminal, IiacCongestionInfo info, LocalTime now) {
    String gateId = info.gateId().trim();
    String operatingHours = info.operatingTime() == null || info.operatingTime().isBlank() ? null : info.operatingTime().trim();
    Integer waitMinutes = parseInt(info.waitTime());
    String id = terminal + "-" + gateId;
    String name = gateName(terminal, gateId);

    if (waitMinutes == null || !isOperating(operatingHours, now)) {
      CongestionLevel closed = CongestionLevel.CLOSED;
      return new CongestionResponse.DepartureHall(id, name, terminal, closed.getLevel(), closed.getLabel(), null, null,
          operatingHours, List.of());
    }
    CongestionLevel level = CongestionLevel.fromWaitMinutes(waitMinutes);
    return new CongestionResponse.DepartureHall(id, name, terminal, level.getLevel(), level.getLabel(), waitMinutes,
        parseInt(info.waitLength()), operatingHours, List.of());
  }

  private static CongestionResponse.TerminalCongestion summarize(Terminal terminal,
                                                                 List<CongestionResponse.DepartureHall> halls) {
    List<Integer> waits = halls.stream()
        .map(CongestionResponse.DepartureHall::waitMinutes)
        .filter(Objects::nonNull)
        .toList();
    if (waits.isEmpty()) {
      return CongestionResponse.TerminalCongestion.of(terminal, CongestionLevel.CLOSED, null);
    }
    int average = (int) Math.round(waits.stream().mapToInt(Integer::intValue).average().orElse(0));
    return CongestionResponse.TerminalCongestion.of(terminal, CongestionLevel.fromWaitMinutes(average), average);
  }

  // "06:00~19:00", "00:00~24:00", 자정을 넘는 범위("22:00~06:00")도 처리
  static boolean isOperating(String operatingHours, LocalTime now) {
    if (operatingHours == null) {
      return false;
    }
    Matcher matcher = OPERATING_TIME.matcher(operatingHours);
    if (!matcher.matches()) {
      return false;
    }
    int start = Integer.parseInt(matcher.group(1)) * 60 + Integer.parseInt(matcher.group(2));
    int end = Integer.parseInt(matcher.group(3)) * 60 + Integer.parseInt(matcher.group(4));
    int minute = now.getHour() * 60 + now.getMinute();
    if (start < end) {
      return start <= minute && minute < end;
    }
    return start > end && (minute >= start || minute < end);
  }

  // T1 "DG3_E" → "출국장 3 동편", T2 "DG1_A" → "출국장 1 A"
  static String gateName(Terminal terminal, String gateId) {
    Matcher matcher = GATE_ID.matcher(gateId);
    if (!matcher.matches()) {
      return gateId;
    }
    String side = matcher.group(2);
    if (terminal == Terminal.T1) {
      side = switch (side) {
        case "E" -> "동편";
        case "W" -> "서편";
        default -> side;
      };
    }
    return "출국장 " + matcher.group(1) + " " + side;
  }

  // "6", "6.0"
  private static Integer parseInt(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    try {
      return (int) Double.parseDouble(value.trim());
    } catch (NumberFormatException e) {
      return null;
    }
  }

  // "20261207205800"
  private static LocalDateTime parseOccurTime(String occurtime) {
    if (occurtime == null || occurtime.trim().length() < 14) {
      return null;
    }
    try {
      return LocalDateTime.parse(occurtime.trim().substring(0, 14), OCCUR_TIME);
    } catch (DateTimeParseException e) {
      return null;
    }
  }

  private record TerminalResult(List<IiacCongestionInfo> items, ExternalApiException error) {
  }
}
