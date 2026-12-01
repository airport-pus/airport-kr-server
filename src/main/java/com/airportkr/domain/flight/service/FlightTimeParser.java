package com.airportkr.domain.flight.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

// 외부 API 시각 문자열 변환. 비었거나 형식이 맞지 않으면 null.
public class FlightTimeParser {

  public static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyyMMdd");
  private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmm");

  private FlightTimeParser() {
  }

  // "202612010610" (인천, 한국공항공사 결과 조회)
  public static LocalDateTime parseDateTime(String yyyyMMddHHmm) {
    if (yyyyMMddHHmm == null || yyyyMMddHHmm.isBlank()) {
      return null;
    }
    try {
      return LocalDateTime.parse(yyyyMMddHHmm.trim(), DATE_TIME);
    } catch (DateTimeParseException e) {
      return null;
    }
  }

  // "0630" + 날짜 (한국공항공사 /info). "630"은 앞에 0을 붙여 읽고, "2400"은 다음 날 00시로 본다.
  public static LocalDateTime atTime(LocalDate date, String hhmm) {
    if (hhmm == null || !hhmm.trim().matches("\\d{3,4}")) {
      return null;
    }
    String value = hhmm.trim().length() == 3 ? "0" + hhmm.trim() : hhmm.trim();
    int hour = Integer.parseInt(value.substring(0, 2));
    int minute = Integer.parseInt(value.substring(2));
    if (hour > 24 || minute > 59) {
      return null;
    }
    return date.atTime(LocalTime.of(hour % 24, minute)).plusDays(hour / 24);
  }
}
