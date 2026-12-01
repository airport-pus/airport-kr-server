package com.airportkr.domain.airport.presentation.dto;

import com.airportkr.domain.airport.domain.Airport;
import com.airportkr.domain.airport.domain.Terminal;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "공항 응답 DTO")
public record AirportResponse(
    @Schema(description = "공항 코드", example = "PUS") String code,
    @Schema(description = "공항 한글명", example = "김해국제공항") String name,
    @Schema(description = "공항 영문명", example = "Gimhae") String nameEn,
    @Schema(description = "여객터미널 (인천만 있음)", example = "[]") List<Terminal> terminals
) {

  public static AirportResponse from(Airport airport) {
    return new AirportResponse(
        airport.name(),
        airport.getNameKo(),
        airport.getNameEn(),
        airport.getTerminals()
    );
  }
}
