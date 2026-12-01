package com.airportkr.domain.airport.exception;

import com.airportkr.common.exception.AirportKrException;
import org.springframework.http.HttpStatus;

public class AirportNotFoundException extends AirportKrException {
  public AirportNotFoundException() {
    super(HttpStatus.NOT_FOUND, "AIRPORT_NOT_FOUND", "지원하지 않는 공항입니다.");
  }
}
