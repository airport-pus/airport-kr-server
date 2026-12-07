package com.airportkr.domain.flight.domain;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(enumAsRef = true, description = """
      운항상태 (원문은 statusLabel)

      - `SCHEDULED`: 예정 (상태 없음)
      - `CHECK_IN`: 수속중
      - `CHECK_IN_CLOSING`: 마감예정
      - `CHECK_IN_CLOSED`: 수속마감
      - `BOARDING_SOON`: 탑승준비, 탑승장 입장
      - `BOARDING`: 탑승중
      - `BOARDING_CLOSED`: 탑승마감
      - `GATE_CHANGED`: 탑승구 변경, 게이트변경
      - `DEPARTED`: 출발
      - `ARRIVED`: 도착
      - `LANDED`: 착륙
      - `DELAYED`: 지연
      - `CANCELLED`: 결항, 사전결항
      - `DIVERTED`: 회항
      - `OTHER`: 그 밖의 상태""")
public enum FlightStatus {

  SCHEDULED,
  CHECK_IN,
  CHECK_IN_CLOSING,
  CHECK_IN_CLOSED,
  BOARDING_SOON,
  BOARDING,
  BOARDING_CLOSED,
  GATE_CHANGED,
  DEPARTED,
  ARRIVED,
  LANDED,
  DELAYED,
  CANCELLED,
  DIVERTED,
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
