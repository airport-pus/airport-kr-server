package com.airportkr.domain.airport.domain;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "공항 운영 기관")
public enum Operator {

  @Schema(description = "한국공항공사")
  KAC,

  @Schema(description = "인천국제공항공사")
  IIAC
}
