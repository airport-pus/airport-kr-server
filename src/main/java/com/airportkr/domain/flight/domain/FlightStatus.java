package com.airportkr.domain.flight.domain;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "운항상태 (원문은 statusLabel)")
public enum FlightStatus {

  @Schema(description = "예정 (상태 없음)")
  SCHEDULED,

  @Schema(description = "수속중")
  CHECK_IN,

  @Schema(description = "마감예정")
  CHECK_IN_CLOSING,

  @Schema(description = "수속마감")
  CHECK_IN_CLOSED,

  @Schema(description = "탑승준비, 탑승장 입장")
  BOARDING_SOON,

  @Schema(description = "탑승중")
  BOARDING,

  @Schema(description = "탑승마감")
  BOARDING_CLOSED,

  @Schema(description = "탑승구 변경, 게이트변경")
  GATE_CHANGED,

  @Schema(description = "출발")
  DEPARTED,

  @Schema(description = "도착")
  ARRIVED,

  @Schema(description = "착륙")
  LANDED,

  @Schema(description = "지연")
  DELAYED,

  @Schema(description = "결항, 사전결항")
  CANCELLED,

  @Schema(description = "회항")
  DIVERTED,

  @Schema(description = "그 밖의 상태")
  OTHER;

  public static FlightStatus from(String label) {
    if (label == null || label.isBlank()) {
      return SCHEDULED;
    }
    // "탑승장 입장"처럼 띄어쓰기가 섞여 오므로 공백을 빼고 비교한다
    return switch (label.replaceAll("\\s+", "")) {
      case "수속중" -> CHECK_IN;
      case "마감예정" -> CHECK_IN_CLOSING;
      case "수속마감" -> CHECK_IN_CLOSED;
      case "탑승준비", "탑승장입장" -> BOARDING_SOON;
      case "탑승중" -> BOARDING;
      case "탑승마감" -> BOARDING_CLOSED;
      case "탑승구변경", "게이트변경" -> GATE_CHANGED;
      case "출발" -> DEPARTED;
      case "도착" -> ARRIVED;
      case "착륙" -> LANDED;
      case "지연" -> DELAYED;
      case "결항", "사전결항" -> CANCELLED;
      case "회항" -> DIVERTED;
      default -> OTHER;
    };
  }
}
