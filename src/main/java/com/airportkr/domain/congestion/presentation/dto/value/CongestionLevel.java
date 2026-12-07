package com.airportkr.domain.congestion.presentation.dto.value;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;

@Getter
@Schema(description = "혼잡 레벨 (0 미운영, 1 원활, 2 보통, 3 혼잡, 4 매우혼잡)")
public enum CongestionLevel {

  CLOSED(0, "미운영"),
  SMOOTH(1, "원활"),
  NORMAL(2, "보통"),
  CONGESTED(3, "혼잡"),
  VERY_CONGESTED(4, "매우혼잡");

  private final int level;
  private final String label;

  CongestionLevel(int level, String label) {
    this.level = level;
    this.label = label;
  }

  // 한국공항공사 CGDR_*_LVL (1.0 처럼 실수로 옴). 없거나 범위 밖이면 미운영
  public static CongestionLevel fromLevel(Double value) {
    if (value == null) {
      return CLOSED;
    }
    for (CongestionLevel level : values()) {
      if (level.level == value.intValue()) {
        return level;
      }
    }
    return CLOSED;
  }

  // 인천공항 공식 기준: 20분 미만 원활, 40분 미만 보통, 60분 미만 혼잡, 그 이상 매우혼잡 (docs/external-apis.md 2-2)
  public static CongestionLevel fromWaitMinutes(int waitMinutes) {
    if (waitMinutes < 20) {
      return SMOOTH;
    }
    if (waitMinutes < 40) {
      return NORMAL;
    }
    return waitMinutes < 60 ? CONGESTED : VERY_CONGESTED;
  }
}
