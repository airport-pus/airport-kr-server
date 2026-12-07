package com.airportkr.domain.airport.domain;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(enumAsRef = true, description = """
      공항 운영 기관

      - `KAC`: 한국공항공사
      - `IIAC`: 인천국제공항공사""")
public enum Operator {

  KAC,
  IIAC
}
