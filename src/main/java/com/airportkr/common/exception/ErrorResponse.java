package com.airportkr.common.exception;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "오류 응답")
public record ErrorResponse(
    @Schema(description = "HTTP 상태 코드", example = "404") int status,
    @Schema(description = "오류 코드", example = "AIRPORT_NOT_FOUND") String errorCode,
    @Schema(description = "오류 메시지", example = "지원하지 않는 공항입니다.") String message,
    @Schema(description = "발생 시각", example = "2026-12-01T10:00:00") LocalDateTime timestamp
) {
  public static ErrorResponse from(AirportKrException errorCode) {
    return new ErrorResponse(
        errorCode.getStatus().value(),
        errorCode.getErrorCode(),
        errorCode.getMessage(),
        LocalDateTime.now()
    );
  }

  public static ErrorResponse from(int status, String errorCode, String message) {
    return new ErrorResponse(
        status,
        errorCode,
        message,
        LocalDateTime.now()
    );
  }
}
