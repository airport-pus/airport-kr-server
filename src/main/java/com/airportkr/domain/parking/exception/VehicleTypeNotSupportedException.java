package com.airportkr.domain.parking.exception;

import com.airportkr.common.exception.AirportKrException;
import org.springframework.http.HttpStatus;

public class VehicleTypeNotSupportedException extends AirportKrException {
  public VehicleTypeNotSupportedException() {
    super(HttpStatus.BAD_REQUEST, "VEHICLE_TYPE_NOT_SUPPORTED", "이 주차장은 해당 차종 요금이 없습니다.");
  }
}
