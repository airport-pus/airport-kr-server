package com.airportkr.common.logging;

import com.airportkr.common.exception.AirportKrException;
import com.airportkr.common.exception.ExternalApiException;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class LoggingUtils {
  public static void warn(AirportKrException exception) {
    String message = getExceptionMessage(exception.getMessage());
    log.warn(message + "\n \t {}", exception);
  }

  public static void warn(ExternalApiException exception) {
    String message = getExceptionMessage(exception.getMessage());
    log.warn(message + " [{}] {}\n \t {}", exception.getSource(), exception.getDetail(), exception);
  }

  public static void warn(Exception exception) {
    String message = getExceptionMessage(exception.getMessage());
    log.warn(message + "\n \t {}", exception);
  }

  public static void error(RuntimeException exception) {
    String message = getExceptionMessage(exception.getMessage());
    log.error(message + "\n \t {}", exception);
  }

  private static String getExceptionMessage(String message) {
    if (message == null || message.isBlank()) {
      return "";
    }
    return message;
  }
}
