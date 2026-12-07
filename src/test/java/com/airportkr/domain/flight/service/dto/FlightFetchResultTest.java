package com.airportkr.domain.flight.service.dto;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class FlightFetchResultTest {

  @Test
  void 가져온_시각은_초_단위까지만_남긴다() {
    FlightFetchResult result = new FlightFetchResult(List.of(), false, LocalDateTime.of(2026, 12, 7, 21, 35, 20, 302_502_300));

    assertThat(result.fetchedAt()).isEqualTo(LocalDateTime.of(2026, 12, 7, 21, 35, 20));
  }
}
