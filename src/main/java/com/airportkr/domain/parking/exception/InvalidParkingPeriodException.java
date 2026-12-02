package com.airportkr.domain.parking.exception;

import com.airportkr.common.exception.AirportKrException;
import org.springframework.http.HttpStatus;

// 출차가 입차보다 빠르거나 같을 때, 주차 기간이 90일을 넘을 때
public class InvalidParkingPeriodException extends AirportKrException {
  public InvalidParkingPeriodException() {
    super(HttpStatus.BAD_REQUEST, "INVALID_ARGUMENT", "주차 기간이 올바르지 않습니다.");
  }
}
