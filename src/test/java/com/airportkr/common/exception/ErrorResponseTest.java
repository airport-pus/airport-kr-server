package com.airportkr.common.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;

class ErrorResponseTest {

  @Test
  void 발생_시각은_초_단위까지만_남긴다() {
    assertThat(ErrorResponse.from(404, "NOT_FOUND", "요청한 경로를 찾을 수 없습니다.").timestamp().getNano()).isZero();
    assertThat(ErrorResponse.from(new AirportKrException(HttpStatus.BAD_REQUEST, "INVALID_ARGUMENT", "잘못된 값이 들어왔습니다."))
        .timestamp().getNano()).isZero();
  }
}
