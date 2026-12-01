package com.airportkr.common.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

  private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

  @Test
  void NullPointerException은_입력_오류가_아니라_500() {
    ResponseEntity<ErrorResponse> response = handler.handleDefineException((RuntimeException) new NullPointerException());

    assertThat(response.getStatusCode().value()).isEqualTo(500);
    assertThat(response.getBody().errorCode()).isEqualTo("SERVER_UNKNOWN");
  }

  @Test
  void 외부_API_오류는_502() {
    ResponseEntity<ErrorResponse> response =
        handler.handleExternalApiException(new ExternalApiException("/x", "SERVICE_KEY_IS_NOT_REGISTERED_ERROR"));

    assertThat(response.getStatusCode().value()).isEqualTo(502);
    assertThat(response.getBody().errorCode()).isEqualTo("EXTERNAL_API_ERROR");
  }
}
