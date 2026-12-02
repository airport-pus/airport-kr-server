package com.airportkr.domain.parking.exception;

import com.airportkr.common.exception.AirportKrException;
import org.springframework.http.HttpStatus;

public class FeeGroupNotFoundException extends AirportKrException {
  public FeeGroupNotFoundException() {
    super(HttpStatus.NOT_FOUND, "FEE_GROUP_NOT_FOUND", "요금표를 찾을 수 없습니다.");
  }
}
