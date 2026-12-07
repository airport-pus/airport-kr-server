package com.airportkr.domain.parking.presentation.dto.value;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;

@Getter
@Schema(enumAsRef = true, description = """
      할인 유형 (중복 할인 불가)

      - `NONE`: 일반 (할인 없음)
      - `COMPACT_CAR`: 경차 (50% 할인)
      - `LOW_EMISSION_1_2`: 저공해 자동차 1·2종 (50% 할인)
      - `LOW_EMISSION_3`: 저공해 자동차 3종 (20% 할인)
      - `DISABLED`: 장애인, 상이등급 국가유공자 등 (50% 할인)
      - `MULTI_CHILD`: 다자녀 (50% 할인, 사전 등록 필요)""")
public enum DiscountType {

  NONE(0),
  COMPACT_CAR(50),
  LOW_EMISSION_1_2(50),
  LOW_EMISSION_3(20),
  DISABLED(50),
  MULTI_CHILD(50);

  private final int discountRate;

  DiscountType(int discountRate) {
    this.discountRate = discountRate;
  }
}
