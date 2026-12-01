package com.airportkr.common.exception;

import com.airportkr.common.logging.LoggingUtils;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@Hidden
@RestControllerAdvice
public class GlobalExceptionHandler {

  @ExceptionHandler(ExternalApiException.class)
  public ResponseEntity<ErrorResponse> handleExternalApiException(ExternalApiException exception) {
    LoggingUtils.warn(exception);

    return ResponseEntity
        .status(exception.getStatus())
        .body(ErrorResponse.from(exception));
  }

  @ExceptionHandler(AirportKrException.class)
  public ResponseEntity<ErrorResponse> handleApplicationException(AirportKrException exception) {
    LoggingUtils.warn(exception);

    return ResponseEntity
        .status(exception.getStatus())
        .body(ErrorResponse.from(exception));
  }

  @ExceptionHandler({MethodArgumentTypeMismatchException.class})
  public ResponseEntity<ErrorResponse> handleDefineException(MethodArgumentTypeMismatchException exception) {
    LoggingUtils.warn(exception);

    return ResponseEntity.status(400)
        .body(ErrorResponse.from(400, "TYPE_MISMATCH", "파라미터 타입이 일치하지 않습니다."));
  }

  @ExceptionHandler({MissingServletRequestParameterException.class})
  public ResponseEntity<ErrorResponse> handleDefineException(MissingServletRequestParameterException exception) {
    LoggingUtils.warn(exception);

    return ResponseEntity.status(400)
        .body(ErrorResponse.from(400, "NULL_VALUE", "필수 값이 누락되었습니다."));
  }

  @ExceptionHandler({
      MethodArgumentNotValidException.class,
      HandlerMethodValidationException.class,
      HttpMessageNotReadableException.class,
      IllegalArgumentException.class
  })
  public ResponseEntity<ErrorResponse> handleInvalidArgument(Exception exception) {
    LoggingUtils.warn(exception);

    return ResponseEntity.status(400)
        .body(ErrorResponse.from(400, "INVALID_ARGUMENT", "잘못된 값이 들어왔습니다."));
  }

  @ExceptionHandler({NoResourceFoundException.class})
  public ResponseEntity<ErrorResponse> handleDefineException(NoResourceFoundException exception) {
    return ResponseEntity.status(404)
        .body(ErrorResponse.from(404, "NOT_FOUND", "요청한 경로를 찾을 수 없습니다."));
  }

  @ExceptionHandler({HttpRequestMethodNotSupportedException.class})
  public ResponseEntity<ErrorResponse> handleDefineException(HttpRequestMethodNotSupportedException exception) {
    return ResponseEntity.status(405)
        .body(ErrorResponse.from(405, "METHOD_NOT_ALLOWED", "지원하지 않는 요청 방식입니다."));
  }

  @ExceptionHandler({RuntimeException.class})
  public ResponseEntity<ErrorResponse> handleDefineException(RuntimeException exception) {
    LoggingUtils.error(exception);

    return ResponseEntity.status(500)
        .body(ErrorResponse.from(500, "SERVER_UNKNOWN", "서버에서 알 수 없는 에러가 발생했습니다."));
  }
}
