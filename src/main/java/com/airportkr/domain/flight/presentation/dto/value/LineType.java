package com.airportkr.domain.flight.presentation.dto.value;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(enumAsRef = true, description = """
      국내선 / 국제선

      - `DOMESTIC`: 국내선
      - `INTERNATIONAL`: 국제선""")
public enum LineType {

  DOMESTIC,
  INTERNATIONAL
}
