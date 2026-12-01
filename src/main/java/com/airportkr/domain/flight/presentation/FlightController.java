package com.airportkr.domain.flight.presentation;

import com.airportkr.domain.airport.domain.Terminal;
import com.airportkr.domain.flight.presentation.dto.FlightListResponse;
import com.airportkr.domain.flight.presentation.dto.value.FlightType;
import com.airportkr.domain.flight.presentation.dto.value.LineType;
import com.airportkr.domain.flight.service.FlightService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalTime;

@RestController
@RequestMapping("/api/airports/{airport}/flights")
@RequiredArgsConstructor
@Tag(name = "Flight API", description = "항공편 API")
public class FlightController {

  private final FlightService flightService;

  @Operation(
      summary = "오늘 항공편 목록 조회",
      description = """
          오늘 출발 또는 도착 항공편을 운항상태·게이트와 함께 조회합니다. 코드쉐어 편은 운항사 편명 한 줄로 묶습니다.
          from 을 보내지 않으면 지금 기준 30분 전 이후 편만 보여줍니다. 편명으로 검색할 때는 from 을 보내지 않으면 시간 제한이 없습니다.
          데이터 출처 일부가 실패하면 partial 이 true 입니다(예: 인천 T1)."""
  )
  @GetMapping(produces = "application/json")
  public FlightListResponse getFlights(
      @Parameter(description = "공항 코드 (GMP, PUS, CJU, ICN)", example = "PUS")
      @PathVariable("airport") String airport,
      @Parameter(description = "출발 / 도착", required = true, example = "DEPARTURE")
      @RequestParam("type") FlightType type,
      @Parameter(description = "국내선 / 국제선 (생략하면 전체)", example = "DOMESTIC")
      @RequestParam(value = "line", required = false) LineType line,
      @Parameter(description = "터미널 (인천만, 생략하면 전체)", example = "T1")
      @RequestParam(value = "terminal", required = false) Terminal terminal,
      @Parameter(description = "편명 검색 (코드쉐어 편명으로도 검색)", example = "KE1505")
      @RequestParam(value = "flightNumber", required = false) String flightNumber,
      @Parameter(description = "이 시각 이후 편만 (HH:mm, 변경 시각이 있으면 변경 시각 기준)", example = "09:30")
      @RequestParam(value = "from", required = false) @DateTimeFormat(pattern = "HH:mm") LocalTime from) {
    return flightService.getFlights(airport, type, line, terminal, flightNumber, from);
  }
}
