package com.airportkr.domain.airport.domain;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(enumAsRef = true, description = """
      인천공항 여객터미널

      - `T1`: 제1여객터미널
      - `T2`: 제2여객터미널""")
public enum Terminal {

  T1,
  T2
}
