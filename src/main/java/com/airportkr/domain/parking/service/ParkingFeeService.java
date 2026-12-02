package com.airportkr.domain.parking.service;

import com.airportkr.common.config.ParkingFeeProperties;
import com.airportkr.common.exception.ExternalApiException;
import com.airportkr.domain.airport.domain.Airport;
import com.airportkr.domain.holiday.service.HolidayService;
import com.airportkr.domain.parking.exception.FeeGroupNotFoundException;
import com.airportkr.domain.parking.exception.InvalidParkingPeriodException;
import com.airportkr.domain.parking.exception.VehicleTypeNotSupportedException;
import com.airportkr.domain.parking.presentation.dto.FeeGroupResponse;
import com.airportkr.domain.parking.presentation.dto.ParkingFeeRequest;
import com.airportkr.domain.parking.presentation.dto.ParkingFeeResponse;
import com.airportkr.domain.parking.presentation.dto.value.DayRule;
import com.airportkr.domain.parking.presentation.dto.value.DiscountType;
import com.airportkr.domain.parking.presentation.dto.value.VehicleType;
import com.airportkr.domain.parking.service.dto.FeeCalculation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class ParkingFeeService {

  private static final long MAX_PARKING_DAYS = 90;
  private static final long MINUTES_PER_DAY = 24 * 60;

  private final ParkingFeeProperties parkingFeeProperties;
  private final HolidayService holidayService;

  public ParkingFeeResponse calculate(String airportCode, ParkingFeeRequest request) {
    Airport airport = Airport.fromCode(airportCode);
    ParkingFeeProperties.FeeGroup group = findGroup(airport, request.feeGroupId());

    ParkingFeeProperties.Rate rate = request.vehicleType() == VehicleType.LARGE ? group.getLarge() : group.getSmall();
    if (rate == null) {
      throw new VehicleTypeNotSupportedException();
    }

    LocalDateTime entryAt = request.entryAt().truncatedTo(ChronoUnit.MINUTES);
    LocalDateTime exitAt = request.exitAt().truncatedTo(ChronoUnit.MINUTES);
    if (!exitAt.isAfter(entryAt) || exitAt.isAfter(entryAt.plusDays(MAX_PARKING_DAYS))) {
      throw new InvalidParkingPeriodException();
    }

    DiscountType discount = request.discount() == null ? DiscountType.NONE : request.discount();

    // 공휴일을 못 받으면 요일만으로 계산하고 partial 로 알린다 (docs/design.md 10장)
    Set<LocalDate> holidays = Set.of();
    boolean partial = false;
    if (group.getDayRule() == DayRule.WEEKDAY_HOLIDAY) {
      try {
        // 요일 판단은 구간 시작 시각으로 하므로 마지막 구간이 시작하는 해까지만 조회한다
        long minutes = Duration.between(entryAt, exitAt).toMinutes();
        LocalDateTime lastBlockStart = entryAt.plusDays((minutes - 1) / MINUTES_PER_DAY);
        holidays = holidaysBetween(entryAt.getYear(), lastBlockStart.getYear());
      } catch (ExternalApiException exception) {
        log.warn("공휴일 정보를 가져오지 못해 요일만으로 계산합니다. [{}] {}", exception.getSource(), exception.getDetail());
        partial = true;
      }
    }

    FeeCalculation calculation = ParkingFeeCalculator.calculate(
        rate, group.getDayRule(), group.getFreeMinutes(), entryAt, exitAt, holidays, discount.getDiscountRate());

    return new ParkingFeeResponse(
        airport.name(),
        group.getId(),
        group.getName(),
        request.vehicleType(),
        entryAt,
        exitAt,
        calculation.fee(),
        calculation.feeBeforeDiscount(),
        discount,
        discount.getDiscountRate(),
        group.getFreeMinutes(),
        partial,
        calculation.blocks().stream().map(ParkingFeeResponse.Block::from).toList()
    );
  }

  public List<FeeGroupResponse> getFeeGroups(String airportCode) {
    Airport airport = Airport.fromCode(airportCode);
    return parkingFeeProperties.getGroups().stream()
        .filter(group -> group.getAirport() == airport)
        .map(FeeGroupResponse::from)
        .toList();
  }

  private ParkingFeeProperties.FeeGroup findGroup(Airport airport, String feeGroupId) {
    return parkingFeeProperties.getGroups().stream()
        .filter(group -> group.getAirport() == airport && group.getId().equalsIgnoreCase(feeGroupId))
        .findFirst()
        .orElseThrow(FeeGroupNotFoundException::new);
  }

  private Set<LocalDate> holidaysBetween(int fromYear, int toYear) {
    Set<LocalDate> holidays = new HashSet<>();
    for (int year = fromYear; year <= toYear; year++) {
      holidays.addAll(holidayService.getHolidays(year));
    }
    return holidays;
  }
}
