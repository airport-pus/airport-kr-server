package com.airportkr.domain.parking.service;

import com.airportkr.common.config.ParkingFeeProperties;
import com.airportkr.domain.airport.domain.Airport;
import com.airportkr.domain.airport.domain.Terminal;
import com.airportkr.domain.airport.exception.AirportNotFoundException;
import com.airportkr.domain.parking.presentation.dto.ParkingLotListResponse;
import com.airportkr.domain.parking.presentation.dto.ParkingLotResponse;
import com.airportkr.domain.parking.presentation.dto.value.ParkingStatus;
import com.airportkr.domain.parking.service.dto.ParkingLotStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ParkingLotServiceTest {

  private static final LocalDateTime AT = LocalDateTime.of(2026, 12, 2, 22, 40, 3);

  private KacParkingLotService kacParkingLotService;
  private IiacParkingLotService iiacParkingLotService;
  private ParkingLotService parkingLotService;

  private static ParkingFeeProperties.Lot lot(String id, Airport airport, Terminal terminal, String name,
                                              String sourceName, String feeGroupId) {
    ParkingFeeProperties.Lot lot = new ParkingFeeProperties.Lot();
    lot.setId(id);
    lot.setAirport(airport);
    lot.setTerminal(terminal);
    lot.setName(name);
    lot.setSourceName(sourceName);
    lot.setFeeGroupId(feeGroupId);
    return lot;
  }

  @BeforeEach
  void setUp() {
    ParkingFeeProperties properties = new ParkingFeeProperties();
    properties.setLots(List.of(
        lot("PUS-P1", Airport.PUS, null, "P1 여객주차장", "P1 여객주차장", "PUS-P1P2"),
        lot("PUS-P2", Airport.PUS, null, "P2 여객주차장", "P2 여객주차장", "PUS-P1P2"),
        lot("PUS-P3", Airport.PUS, null, "P3 여객(화물)주차장", "P3 여객(화물)", "PUS-P3"),
        lot("ICN-T1-SHORT-B1", Airport.ICN, Terminal.T1, "단기주차장 지하1층", "T1 단기주차장지하1층", "ICN-SHORT")));
    kacParkingLotService = mock(KacParkingLotService.class);
    iiacParkingLotService = mock(IiacParkingLotService.class);
    parkingLotService = new ParkingLotService(properties, kacParkingLotService, iiacParkingLotService);
  }

  @Test
  void 대응표_순서로_ID와_요금표를_붙인다() {
    when(kacParkingLotService.getParkingLots(Airport.PUS)).thenReturn(List.of(
        new ParkingLotStatus("P3 여객(화물)", 804, 878, "혼잡", AT),
        new ParkingLotStatus("P1 여객주차장", 1653, 2005, "원활", AT.minusMinutes(1))));

    ParkingLotListResponse response = parkingLotService.getParkingLots("pus");

    assertThat(response.airport()).isEqualTo("PUS");
    assertThat(response.updatedAt()).isEqualTo(AT);
    assertThat(response.parkingLots()).containsExactly(
        new ParkingLotResponse("PUS-P1", "P1 여객주차장", null, "PUS-P1P2", 2005, 1653, 352, 82.4,
            ParkingStatus.SMOOTH, "원활"),
        new ParkingLotResponse("PUS-P3", "P3 여객(화물)주차장", null, "PUS-P3", 878, 804, 74, 91.6,
            ParkingStatus.CONGESTED, "혼잡"));
    verifyNoInteractions(iiacParkingLotService);
  }

  @Test
  void 한국공항공사는_API_상태를_그대로_쓴다() {
    when(kacParkingLotService.getParkingLots(Airport.PUS)).thenReturn(List.of(
        new ParkingLotStatus("P1 여객주차장", 1950, 2005, "원활", AT)));

    ParkingLotResponse lot = parkingLotService.getParkingLots("PUS").parkingLots().get(0);

    assertThat(lot.occupancyRate()).isEqualTo(97.3);
    assertThat(lot.status()).isEqualTo(ParkingStatus.SMOOTH);
  }

  @Test
  void 상태를_알_수_없으면_점유율로_정한다() {
    when(kacParkingLotService.getParkingLots(Airport.PUS)).thenReturn(List.of(
        new ParkingLotStatus("P1 여객주차장", 1960, 2005, "정보없음", AT)));

    assertThat(parkingLotService.getParkingLots("PUS").parkingLots().get(0).status()).isEqualTo(ParkingStatus.CONGESTED);
  }

  @Test
  void 인천은_점유율로_상태를_정하고_터미널을_붙인다() {
    when(iiacParkingLotService.getParkingLots()).thenReturn(List.of(
        new ParkingLotStatus("T1 단기주차장지하1층", 515, 520, null, AT)));

    ParkingLotResponse lot = parkingLotService.getParkingLots("ICN").parkingLots().get(0);

    assertThat(lot.id()).isEqualTo("ICN-T1-SHORT-B1");
    assertThat(lot.terminal()).isEqualTo(Terminal.T1);
    assertThat(lot.feeGroupId()).isEqualTo("ICN-SHORT");
    assertThat(lot.occupancyRate()).isEqualTo(99.0);
    assertThat(lot.status()).isEqualTo(ParkingStatus.FULL);
    assertThat(lot.statusLabel()).isEqualTo("만차");
    verifyNoInteractions(kacParkingLotService);
  }

  @Test
  void 주차_대수가_면수보다_많으면_남은_면수는_0() {
    when(iiacParkingLotService.getParkingLots()).thenReturn(List.of(
        new ParkingLotStatus("T1 단기주차장지하1층", 530, 520, null, AT)));

    ParkingLotResponse lot = parkingLotService.getParkingLots("ICN").parkingLots().get(0);

    assertThat(lot.availableSpaces()).isZero();
    assertThat(lot.occupancyRate()).isEqualTo(101.9);
  }

  @Test
  void 대응표에_없는_주차장은_ID_없이_끝에_붙인다() {
    when(kacParkingLotService.getParkingLots(Airport.PUS)).thenReturn(List.of(
        new ParkingLotStatus("P4 여객(화물)", 100, 400, "원활", AT),
        new ParkingLotStatus("P2 여객주차장", 2296, 2453, "혼잡", AT)));

    List<ParkingLotResponse> lots = parkingLotService.getParkingLots("PUS").parkingLots();

    assertThat(lots).extracting(ParkingLotResponse::id).containsExactly("PUS-P2", null);
    assertThat(lots.get(1).name()).isEqualTo("P4 여객(화물)");
    assertThat(lots.get(1).feeGroupId()).isNull();
  }

  @Test
  void 주차장이_없으면_빈_목록과_기준_시각_null() {
    when(kacParkingLotService.getParkingLots(Airport.PUS)).thenReturn(List.of());

    ParkingLotListResponse response = parkingLotService.getParkingLots("PUS");

    assertThat(response.parkingLots()).isEmpty();
    assertThat(response.updatedAt()).isNull();
  }

  @Test
  void 없는_공항은_404() {
    assertThatThrownBy(() -> parkingLotService.getParkingLots("XXX")).isInstanceOf(AirportNotFoundException.class);
  }
}
