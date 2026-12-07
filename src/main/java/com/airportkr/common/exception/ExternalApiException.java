package com.airportkr.common.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class ExternalApiException extends AirportKrException {
  private final String source;
  private final String detail;

  public ExternalApiException(String source, String detail) {
    super(HttpStatus.BAD_GATEWAY, "EXTERNAL_API_ERROR", "외부 데이터 제공처에서 오류가 발생했습니다.");
    this.source = source;
    this.detail = detail;
  }

  private ExternalApiException(HttpStatus status, String errorCode, String message, String source, String detail) {
    super(status, errorCode, message);
    this.source = source;
    this.detail = detail;
  }

  // 최근 실패를 다시 던질 때 쓴다 (같은 상태·코드, 로그에서 구분되게 detail 앞에 표시)
  public ExternalApiException recentFailure() {
    return new ExternalApiException(getStatus(), getErrorCode(), getMessage(), source, "최근 실패 재사용: " + detail);
  }

  public static ExternalApiException timeout(String source, String detail) {
    return new ExternalApiException(
        HttpStatus.GATEWAY_TIMEOUT, "EXTERNAL_API_TIMEOUT", "외부 데이터 제공처의 응답이 늦습니다.", source, detail);
  }
}
