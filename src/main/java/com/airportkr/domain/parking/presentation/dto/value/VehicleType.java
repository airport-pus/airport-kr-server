package com.airportkr.domain.parking.presentation.dto.value;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(enumAsRef = true, description = """
      차종

      - `SMALL`: 소형 (승용차 전 차종, 15인승 이하 승합차, 1톤 이하 화물차)
      - `LARGE`: 대형 (16인승 이상 승합차, 1톤 초과 화물차)""")
public enum VehicleType {

  SMALL,
  LARGE
}
