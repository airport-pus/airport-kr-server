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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ParkingFeeServiceTest {

  private HolidayService holidayService;
  private ParkingFeeService parkingFeeService;

  private static ParkingFeeProperties.Rate rate(int baseMinutes, int baseFee, int unitMinutes, int unitFee,
                                                int maxWeekday, int maxHoliday) {
    ParkingFeeProperties.Rate rate = new ParkingFeeProperties.Rate();
    rate.setBaseMinutes(baseMinutes);
    rate.setBaseFee(baseFee);
    rate.setUnitMinutes(unitMinutes);
    rate.setUnitFee(unitFee);
    rate.setMaxWeekday(maxWeekday);
    rate.setMaxHoliday(maxHoliday);
    return rate;
  }

  private static ParkingFeeProperties.FeeGroup group(String id, Airport airport, String name, DayRule dayRule,
                                                     int freeMinutes, ParkingFeeProperties.Rate small,
                                                     ParkingFeeProperties.Rate large) {
    ParkingFeeProperties.FeeGroup group = new ParkingFeeProperties.FeeGroup();
    group.setId(id);
    group.setAirport(airport);
    group.setName(name);
    group.setDayRule(dayRule);
    group.setFreeMinutes(freeMinutes);
    group.setSmall(small);
    group.setLarge(large);
    return group;
  }

  @BeforeEach
  void setUp() {
    ParkingFeeProperties properties = new ParkingFeeProperties();
    properties.setGroups(List.of(
        group("PUS-P1P2", Airport.PUS, "P1, P2 여객주차장", DayRule.WEEKDAY_HOLIDAY, 20,
            rate(30, 900, 10, 300, 10000, 15000), rate(30, 1200, 10, 400, 9000, 13000)),
        group("ICN-SHORT", Airport.ICN, "단기주차장", DayRule.ALL_DAYS, 10,
            rate(30, 1200, 15, 600, 24000, 24000), null)));
    holidayService = mock(HolidayService.class);
    when(holidayService.getHolidays(anyInt())).thenReturn(Set.of());
    parkingFeeService = new ParkingFeeService(properties, holidayService);
  }

  private static ParkingFeeRequest request(String feeGroupId, VehicleType vehicleType, LocalDateTime entryAt,
                                           LocalDateTime exitAt, DiscountType discount) {
    return new ParkingFeeRequest(feeGroupId, vehicleType, entryAt, exitAt, discount);
  }

  // 2026-12-03 은 목요일
  private static LocalDateTime dec(int day, int hour, int minute) {
    return LocalDateTime.of(2026, 12, day, hour, minute);
  }

  @Test
  void 요금을_계산하고_요금표_정보를_담는다() {
    ParkingFeeResponse response = parkingFeeService.calculate("pus",
        request("PUS-P1P2", VehicleType.SMALL, dec(3, 10, 0), dec(3, 12, 0), null));

    assertThat(response.airport()).isEqualTo("PUS");
    assertThat(response.feeGroupId()).isEqualTo("PUS-P1P2");
    assertThat(response.feeGroupName()).isEqualTo("P1, P2 여객주차장");
    assertThat(response.fee()).isEqualTo(3600);
    assertThat(response.feeBeforeDiscount()).isEqualTo(3600);
    assertThat(response.freeMinutes()).isEqualTo(20);
    assertThat(response.partial()).isFalse();
    assertThat(response.blocks()).hasSize(1);
  }

  @Test
  void 감면을_적용한다() {
    ParkingFeeResponse response = parkingFeeService.calculate("PUS",
        request("PUS-P1P2", VehicleType.SMALL, dec(3, 10, 0), dec(3, 12, 0), DiscountType.COMPACT_CAR));

    assertThat(response.fee()).isEqualTo(1800);
    assertThat(response.feeBeforeDiscount()).isEqualTo(3600);
    assertThat(response.discount()).isEqualTo(DiscountType.COMPACT_CAR);
    assertThat(response.discountRate()).isEqualTo(50);
  }

  @Test
  void 할인이_없으면_NONE() {
    ParkingFeeResponse response = parkingFeeService.calculate("PUS",
        request("PUS-P1P2", VehicleType.SMALL, dec(3, 10, 0), dec(3, 12, 0), null));

    assertThat(response.discount()).isEqualTo(DiscountType.NONE);
    assertThat(response.discountRate()).isZero();
  }

  @Test
  void 대형_요금() {
    ParkingFeeResponse response = parkingFeeService.calculate("PUS",
        request("PUS-P1P2", VehicleType.LARGE, dec(3, 10, 0), dec(3, 12, 0), null));

    assertThat(response.fee()).isEqualTo(4800);
  }

  @Test
  void 다른_공항의_요금표는_404() {
    assertThatThrownBy(() -> parkingFeeService.calculate("ICN",
        request("PUS-P1P2", VehicleType.SMALL, dec(3, 10, 0), dec(3, 12, 0), null)))
        .isInstanceOf(FeeGroupNotFoundException.class);
  }

  @Test
  void 대형_요금이_없으면_400() {
    assertThatThrownBy(() -> parkingFeeService.calculate("ICN",
        request("ICN-SHORT", VehicleType.LARGE, dec(3, 10, 0), dec(3, 12, 0), null)))
        .isInstanceOf(VehicleTypeNotSupportedException.class);
  }

  @Test
  void 출차가_입차보다_빠르거나_같으면_400() {
    assertThatThrownBy(() -> parkingFeeService.calculate("PUS",
        request("PUS-P1P2", VehicleType.SMALL, dec(3, 10, 0), dec(3, 10, 0), null)))
        .isInstanceOf(InvalidParkingPeriodException.class);
    assertThatThrownBy(() -> parkingFeeService.calculate("PUS",
        request("PUS-P1P2", VehicleType.SMALL, dec(3, 10, 0), dec(3, 9, 0), null)))
        .isInstanceOf(InvalidParkingPeriodException.class);
  }

  @Test
  void 구십일_초과는_400_구십일은_허용() {
    LocalDateTime entry = dec(3, 10, 0);

    assertThat(parkingFeeService.calculate("PUS",
        request("PUS-P1P2", VehicleType.SMALL, entry, entry.plusDays(90), null)).fee()).isPositive();
    assertThatThrownBy(() -> parkingFeeService.calculate("PUS",
        request("PUS-P1P2", VehicleType.SMALL, entry, entry.plusDays(90).plusMinutes(1), null)))
        .isInstanceOf(InvalidParkingPeriodException.class);
  }

  @Test
  void 초는_버린다() {
    ParkingFeeResponse response = parkingFeeService.calculate("PUS",
        request("PUS-P1P2", VehicleType.SMALL, dec(3, 10, 0).plusSeconds(59), dec(3, 10, 20).plusSeconds(30), null));

    assertThat(response.fee()).isZero();
    assertThat(response.entryAt()).isEqualTo(dec(3, 10, 0));
    assertThat(response.exitAt()).isEqualTo(dec(3, 10, 20));
  }

  @Test
  void 공휴일_API가_실패하면_요일만으로_계산하고_partial() {
    when(holidayService.getHolidays(2026)).thenThrow(new ExternalApiException("/holiday", "SERVICE ERROR"));

    ParkingFeeResponse response = parkingFeeService.calculate("PUS", request("PUS-P1P2", VehicleType.SMALL,
        LocalDateTime.of(2026, 6, 3, 10, 0), LocalDateTime.of(2026, 6, 4, 9, 0), null));

    assertThat(response.fee()).isEqualTo(10000);
    assertThat(response.partial()).isTrue();
  }

  @Test
  void 평일_공휴일은_휴일_상한() {
    when(holidayService.getHolidays(2026)).thenReturn(Set.of(LocalDate.of(2026, 6, 3)));

    ParkingFeeResponse response = parkingFeeService.calculate("PUS", request("PUS-P1P2", VehicleType.SMALL,
        LocalDateTime.of(2026, 6, 3, 10, 0), LocalDateTime.of(2026, 6, 4, 9, 0), null));

    assertThat(response.fee()).isEqualTo(15000);
    assertThat(response.partial()).isFalse();
  }

  @Test
  void 인천은_공휴일을_조회하지_않는다() {
    parkingFeeService.calculate("ICN", request("ICN-SHORT", VehicleType.SMALL, dec(3, 10, 0), dec(4, 10, 10), null));

    verifyNoInteractions(holidayService);
  }

  @Test
  void 연말에_걸치면_두_해를_조회한다() {
    parkingFeeService.calculate("PUS", request("PUS-P1P2", VehicleType.SMALL,
        LocalDateTime.of(2026, 12, 31, 10, 0), LocalDateTime.of(2027, 1, 2, 10, 0), null));

    verify(holidayService).getHolidays(2026);
    verify(holidayService).getHolidays(2027);
  }

  @Test
  void 마지막_구간이_그해에_시작하면_다음_해는_조회하지_않는다() {
    parkingFeeService.calculate("PUS", request("PUS-P1P2", VehicleType.SMALL,
        LocalDateTime.of(2026, 12, 31, 0, 10), LocalDateTime.of(2027, 1, 1, 0, 5), null));

    verify(holidayService).getHolidays(2026);
    verify(holidayService, never()).getHolidays(2027);
  }

  @Test
  void 요금표_목록은_공항_것만() {
    List<FeeGroupResponse> groups = parkingFeeService.getFeeGroups("pus");

    assertThat(groups).extracting(FeeGroupResponse::id).containsExactly("PUS-P1P2");
    assertThat(groups.get(0).small().maxHoliday()).isEqualTo(15000);
    assertThat(groups.get(0).large().baseFee()).isEqualTo(1200);
    assertThat(parkingFeeService.getFeeGroups("ICN").get(0).large()).isNull();
  }
}
