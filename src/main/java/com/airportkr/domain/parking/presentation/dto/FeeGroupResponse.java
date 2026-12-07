package com.airportkr.domain.parking.presentation.dto;

import com.airportkr.common.config.ParkingFeeProperties;
import com.airportkr.domain.parking.presentation.dto.value.DayRule;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "요금표 응답 DTO")
public record FeeGroupResponse(
    @Schema(description = "요금표 ID (요금 계산 요청에 사용)", example = "PUS-P1P2") String id,
    @Schema(description = "요금표 이름", example = "P1, P2 여객주차장") String name,
    @Schema(description = "요일 구분 방식", example = "WEEKDAY_HOLIDAY") DayRule dayRule,
    @Schema(description = "무료 시간 (분)", example = "20") int freeMinutes,
    @Schema(description = "소형 요금") Rate small,
    @Schema(description = "대형 요금 (없으면 null)") Rate large
) {

  @Schema(name = "FeeRate", description = "차종별 요금")
  public record Rate(
      @Schema(description = "기본 시간 (분)", example = "30") int baseMinutes,
      @Schema(description = "기본요금 (원)", example = "900") int baseFee,
      @Schema(description = "추가 단위 (분)", example = "10") int unitMinutes,
      @Schema(description = "추가 단위요금 (원)", example = "300") int unitFee,
      @Schema(description = "하루 최대요금, 평일 (원)", example = "10000") int maxWeekday,
      @Schema(description = "하루 최대요금, 휴일 (원, 인천은 평일과 같음)", example = "15000") int maxHoliday
  ) {

    public static Rate from(ParkingFeeProperties.Rate rate) {
      if (rate == null) {
        return null;
      }
      return new Rate(rate.getBaseMinutes(), rate.getBaseFee(), rate.getUnitMinutes(), rate.getUnitFee(),
          rate.getMaxWeekday(), rate.getMaxHoliday());
    }
  }

  public static FeeGroupResponse from(ParkingFeeProperties.FeeGroup group) {
    return new FeeGroupResponse(
        group.getId(),
        group.getName(),
        group.getDayRule(),
        group.getFreeMinutes(),
        Rate.from(group.getSmall()),
        Rate.from(group.getLarge())
    );
  }
}
