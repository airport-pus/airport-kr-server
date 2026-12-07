package com.airportkr.domain.parking.presentation;

import com.airportkr.domain.parking.presentation.dto.ParkingLotListResponse;
import com.airportkr.domain.parking.service.ParkingLotService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/airports/{airport}/parking-lots")
@RequiredArgsConstructor
@Tag(name = "Parking Lot API", description = "주차장 현황 API")
public class ParkingLotController {

  private final ParkingLotService parkingLotService;

  @Operation(
      summary = "주차장 현황 조회",
      description = """
          공항 주차장별 전체 면수, 주차 대수, 남은 면수, 점유율, 혼잡 상태를 조회합니다. 원본은 1분마다 갱신됩니다.
          김포·김해·제주는 한국공항공사가 주는 혼잡 상태를 쓰고, 인천은 점유율로 정합니다(90% 미만 원활, 98% 미만 혼잡, 그 이상 만차).
          feeGroupId 로 주차요금을 계산할 수 있습니다."""
  )
  @GetMapping(produces = "application/json")
  public ParkingLotListResponse getParkingLots(
      @Parameter(description = "공항 코드 (GMP, PUS, CJU, ICN)", example = "GMP")
      @PathVariable("airport") String airport) {
    return parkingLotService.getParkingLots(airport);
  }
}
