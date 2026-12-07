package com.airportkr.domain.congestion.presentation;

import com.airportkr.domain.congestion.presentation.dto.CongestionResponse;
import com.airportkr.domain.congestion.service.CongestionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/airports/{airport}/congestion")
@RequiredArgsConstructor
@Tag(name = "Congestion API", description = "출국장 혼잡도 API")
public class CongestionController {

  private final CongestionService congestionService;

  @Operation(
      summary = "출국장 혼잡도 조회",
      description = """
          레벨: 0 미운영, 1 원활, 2 보통, 3 혼잡, 4 매우혼잡. 원본은 1분마다 갱신됩니다.
          김포·김해·제주는 국내선 출국장 기준이며, 3구간(체크인→신분확인, 신분확인→보안검색, 보안검색→탑승) 레벨을 줍니다.
          인천은 출국장별 대기시간을 20·40·60분 기준으로 바꾸고, 운영시간 밖인 출국장은 미운영입니다.
          인천 터미널 레벨은 운영 중인 출국장 평균 대기시간, 공항 전체는 두 터미널 중 높은 레벨입니다.
          인천 T1·T2 중 한쪽만 실패하면 partial 이 true 입니다."""
  )
  @GetMapping(produces = "application/json")
  public CongestionResponse getCongestion(
      @Parameter(description = "공항 코드 (GMP, PUS, CJU, ICN)", example = "ICN")
      @PathVariable("airport") String airport) {
    return congestionService.getCongestion(airport);
  }
}
