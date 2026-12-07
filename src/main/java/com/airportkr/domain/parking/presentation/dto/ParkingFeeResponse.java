package com.airportkr.domain.parking.presentation.dto;

import com.airportkr.domain.parking.presentation.dto.value.DayType;
import com.airportkr.domain.parking.presentation.dto.value.DiscountType;
import com.airportkr.domain.parking.presentation.dto.value.VehicleType;
import com.airportkr.domain.parking.service.dto.FeeCalculation;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "주차요금 계산 응답 DTO")
public record ParkingFeeResponse(
    @Schema(description = "공항 코드", example = "PUS") String airport,
    @Schema(description = "요금표 ID", example = "PUS-P1P2") String feeGroupId,
    @Schema(description = "요금표 이름", example = "P1, P2 여객주차장") String feeGroupName,
    @Schema(description = "차종", example = "SMALL") VehicleType vehicleType,
    @Schema(description = "입차 일시 (분 단위)", example = "2026-12-03T10:00:00") LocalDateTime entryAt,
    @Schema(description = "출차 일시 (분 단위)", example = "2026-12-04T20:00:00") LocalDateTime exitAt,
    @Schema(description = "예상 주차요금 (할인 후, 원)", example = "12500") int fee,
    @Schema(description = "할인 전 요금 (원)", example = "25000") int feeBeforeDiscount,
    @Schema(description = "할인 유형", example = "COMPACT_CAR") DiscountType discount,
    @Schema(description = "할인율 (%)", example = "50") int discountRate,
    @Schema(description = "무료 시간 (분)", example = "20") int freeMinutes,
    @Schema(description = "공휴일 정보를 확인하지 못해 요일만으로 계산했는지", example = "false") boolean partial,
    @Schema(description = "24시간 구간별 내역 (무료면 빈 목록)") List<Block> blocks
) {

  @Schema(name = "ParkingFeeBlock", description = "24시간 구간")
  public record Block(
      @Schema(description = "구간 시작", example = "2026-12-03T10:00:00") LocalDateTime startAt,
      @Schema(description = "구간 끝", example = "2026-12-04T10:00:00") LocalDateTime endAt,
      @Schema(description = "적용한 요금 구분", example = "WEEKDAY") DayType dayType,
      @Schema(description = "구간 요금 (원)", example = "10000") int fee,
      @Schema(description = "하루 최대요금으로 상한을 적용했는지", example = "true") boolean capped
  ) {

    public static Block from(FeeCalculation.Block block) {
      return new Block(block.startAt(), block.endAt(), block.dayType(), block.fee(), block.capped());
    }
  }
}
