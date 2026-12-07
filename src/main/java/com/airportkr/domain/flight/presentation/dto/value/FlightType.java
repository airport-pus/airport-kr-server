package com.airportkr.domain.flight.presentation.dto.value;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(enumAsRef = true, description = """
      출발 / 도착

      - `DEPARTURE`: 출발
      - `ARRIVAL`: 도착""")
public enum FlightType {

  DEPARTURE,
  ARRIVAL
}
