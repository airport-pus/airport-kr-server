package com.airportkr.domain.flight.domain;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;

@Getter
@Schema(enumAsRef = true, description = """
      운항상태 (화면에 보일 이름은 statusLabel, 공항이 보낸 원문은 statusText)

      - `SCHEDULED`: 예정 (원문 없음)
      - `CHECK_IN`: 수속중
      - `CHECK_IN_CLOSING`: 마감예정
      - `CHECK_IN_CLOSED`: 수속마감
      - `BOARDING_SOON`: 탑승준비 (원문: 탑승준비, 탑승장 입장)
      - `BOARDING`: 탑승중
      - `BOARDING_CLOSED`: 탑승마감
      - `GATE_CHANGED`: 탑승구 변경 (원문: 탑승구 변경, 게이트변경)
      - `DEPARTED`: 출발
      - `ARRIVED`: 도착
      - `LANDED`: 착륙
      - `DELAYED`: 지연
      - `CANCELLED`: 결항 (원문: 결항, 사전결항)
      - `DIVERTED`: 회항
      - `OTHER`: 그 밖의 상태 (이름은 원문 그대로)""")
public enum FlightStatus {

  SCHEDULED("예정"),
  CHECK_IN("수속중"),
  CHECK_IN_CLOSING("마감예정"),
  CHECK_IN_CLOSED("수속마감"),
  BOARDING_SOON("탑승준비"),
  BOARDING("탑승중"),
  BOARDING_CLOSED("탑승마감"),
  GATE_CHANGED("탑승구 변경"),
  DEPARTED("출발"),
  ARRIVED("도착"),
  LANDED("착륙"),
  DELAYED("지연"),
  CANCELLED("결항"),
  DIVERTED("회항"),
  OTHER("기타");

  private final String label;

  FlightStatus(String label) {
    this.label = label;
  }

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

  // 화면에 보일 이름. 모르는 상태(OTHER)는 새 값이라도 보이도록 원문을 그대로 쓴다
  public String labelOf(String original) {
    return this == OTHER ? original.strip() : label;
  }
}
