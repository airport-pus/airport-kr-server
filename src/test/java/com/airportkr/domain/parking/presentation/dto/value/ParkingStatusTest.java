package com.airportkr.domain.parking.presentation.dto.value;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ParkingStatusTest {

  @Test
  void 점유율_90_미만_원활_98_미만_혼잡_그_이상_만차() {
    assertThat(ParkingStatus.fromOccupancyRate(0)).isEqualTo(ParkingStatus.SMOOTH);
    assertThat(ParkingStatus.fromOccupancyRate(89.9)).isEqualTo(ParkingStatus.SMOOTH);
    assertThat(ParkingStatus.fromOccupancyRate(90.0)).isEqualTo(ParkingStatus.CONGESTED);
    assertThat(ParkingStatus.fromOccupancyRate(97.9)).isEqualTo(ParkingStatus.CONGESTED);
    assertThat(ParkingStatus.fromOccupancyRate(98.0)).isEqualTo(ParkingStatus.FULL);
    assertThat(ParkingStatus.fromOccupancyRate(105.3)).isEqualTo(ParkingStatus.FULL);
  }

  @Test
  void 한국공항공사_상태_이름() {
    assertThat(ParkingStatus.fromLabel("원활")).contains(ParkingStatus.SMOOTH);
    assertThat(ParkingStatus.fromLabel(" 혼잡 ")).contains(ParkingStatus.CONGESTED);
    assertThat(ParkingStatus.fromLabel("만차")).contains(ParkingStatus.FULL);
    assertThat(ParkingStatus.fromLabel("정보없음")).isEmpty();
    assertThat(ParkingStatus.fromLabel(null)).isEmpty();
  }
}
