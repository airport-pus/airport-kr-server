package com.airportkr.domain.flight.presentation.dto.value;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "출발 / 도착")
public enum FlightType {

  @Schema(description = "출발")
  DEPARTURE,

  @Schema(description = "도착")
  ARRIVAL
}
