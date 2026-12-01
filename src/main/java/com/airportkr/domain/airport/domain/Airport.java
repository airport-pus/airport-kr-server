package com.airportkr.domain.airport.domain;

import com.airportkr.domain.airport.exception.AirportNotFoundException;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;

import java.util.List;
import java.util.Locale;

@Getter
@Schema(description = "지원 공항 (IATA 코드)")
public enum Airport {

  @Schema(description = "김포국제공항")
  GMP("김포국제공항", "Gimpo", Operator.KAC, List.of()),

  @Schema(description = "김해국제공항")
  PUS("김해국제공항", "Gimhae", Operator.KAC, List.of()),

  @Schema(description = "제주국제공항")
  CJU("제주국제공항", "Jeju", Operator.KAC, List.of()),

  @Schema(description = "인천국제공항")
  ICN("인천국제공항", "Incheon", Operator.IIAC, List.of(Terminal.T1, Terminal.T2));

  private final String nameKo;
  private final String nameEn;
  private final Operator operator;
  private final List<Terminal> terminals;

  Airport(String nameKo, String nameEn, Operator operator, List<Terminal> terminals) {
    this.nameKo = nameKo;
    this.nameEn = nameEn;
    this.operator = operator;
    this.terminals = terminals;
  }

  public static Airport fromCode(String code) {
    if (code != null) {
      String upperCode = code.trim().toUpperCase(Locale.ROOT);
      for (Airport airport : values()) {
        if (airport.name().equals(upperCode)) {
          return airport;
        }
      }
    }
    throw new AirportNotFoundException();
  }
}
