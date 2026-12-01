package com.airportkr.common.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class AirportKrException extends RuntimeException {
  private final HttpStatus status;
  private final String errorCode;

  public AirportKrException(HttpStatus status, String errorCode, String message) {
    super(message);
    this.status = status;
    this.errorCode = errorCode;
  }
}
