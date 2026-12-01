package com.airportkr.domain.flight.presentation.dto.value;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "국내선 / 국제선")
public enum LineType {

  @Schema(description = "국내선")
  DOMESTIC,

  @Schema(description = "국제선")
  INTERNATIONAL
}
