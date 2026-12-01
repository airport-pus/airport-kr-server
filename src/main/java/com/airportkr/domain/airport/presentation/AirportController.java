package com.airportkr.domain.airport.presentation;

import com.airportkr.domain.airport.presentation.dto.AirportResponse;
import com.airportkr.domain.airport.service.AirportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/airports")
@RequiredArgsConstructor
@Tag(name = "Airport API", description = "공항 API")
public class AirportController {

  private final AirportService airportService;

  @Operation(
      summary = "지원 공항 목록 조회",
      description = "서비스가 지원하는 공항과 터미널을 조회합니다."
  )
  @GetMapping(produces = "application/json")
  public List<AirportResponse> getAirports() {
    return airportService.getAirports();
  }
}
