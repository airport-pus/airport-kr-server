package com.airportkr.domain.parking.presentation;

import com.airportkr.domain.parking.presentation.dto.FeeGroupResponse;
import com.airportkr.domain.parking.presentation.dto.ParkingFeeRequest;
import com.airportkr.domain.parking.presentation.dto.ParkingFeeResponse;
import com.airportkr.domain.parking.service.ParkingFeeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/airports/{airport}/parking-fee")
@RequiredArgsConstructor
@Tag(name = "Parking Fee API", description = "주차요금 API")
public class ParkingFeeController {

  private final ParkingFeeService parkingFeeService;

  @Operation(
      summary = "예상 주차요금 계산",
      description = """
          입차·출차 일시와 요금표, 차종, 할인 유형으로 예상 주차요금을 계산합니다. 24시간 구간별 내역을 함께 돌려줍니다.
          김포·김해·제주는 월~목 평일 요금, 금~일과 법정공휴일은 휴일 요금입니다. 인천은 요일 구분이 없습니다.
          공휴일 정보를 가져오지 못하면 요일만으로 계산하고 partial 이 true 입니다. 주차 기간은 90일까지입니다."""
  )
  @PostMapping(produces = "application/json")
  public ParkingFeeResponse calculate(
      @Parameter(description = "공항 코드 (GMP, PUS, CJU, ICN)", example = "PUS")
      @PathVariable("airport") String airport,
      @io.swagger.v3.oas.annotations.parameters.RequestBody(description = "주차요금 계산 요청 데이터", required = true)
      @Valid @RequestBody ParkingFeeRequest request) {
    return parkingFeeService.calculate(airport, request);
  }

  @Operation(
      summary = "요금표 목록 조회",
      description = "공항의 주차장 요금표(요금표 ID, 무료 시간, 차종별 기본·추가·최대요금)를 조회합니다."
  )
  @GetMapping(value = "/groups", produces = "application/json")
  public List<FeeGroupResponse> getFeeGroups(
      @Parameter(description = "공항 코드 (GMP, PUS, CJU, ICN)", example = "PUS")
      @PathVariable("airport") String airport) {
    return parkingFeeService.getFeeGroups(airport);
  }
}
