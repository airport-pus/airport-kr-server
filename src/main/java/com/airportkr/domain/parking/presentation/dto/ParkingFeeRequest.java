package com.airportkr.domain.parking.presentation.dto;

import com.airportkr.domain.parking.presentation.dto.value.DiscountType;
import com.airportkr.domain.parking.presentation.dto.value.VehicleType;
import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

@Schema(description = "주차요금 계산 요청 DTO")
public record ParkingFeeRequest(

    @Schema(description = "요금표 ID (요금표 목록 API의 id)", example = "PUS-P1P2")
    @NotBlank
    String feeGroupId,

    @Schema(description = "차종", example = "SMALL")
    @NotNull
    VehicleType vehicleType,

    // 한국 시간만 받는다. "Z"나 "+09:00"이 붙으면 400 (그대로 읽으면 시간대가 무시되어 어긋남)
    @Schema(description = "입차 일시 (한국 시간, yyyy-MM-ddTHH:mm[:ss], 시간대 표기 없이)", example = "2026-12-03T10:00",
        type = "string", format = "")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm[:ss]")
    @NotNull
    LocalDateTime entryAt,

    @Schema(description = "출차 일시 (한국 시간, 입차 후 90일 이내, 시간대 표기 없이)", example = "2026-12-04T20:00",
        type = "string", format = "")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm[:ss]")
    @NotNull
    LocalDateTime exitAt,

    @Schema(description = "할인 유형 (생략하면 NONE)", example = "COMPACT_CAR")
    DiscountType discount
) {
}
