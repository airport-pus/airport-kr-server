package com.airportkr.domain.congestion.service;

import com.airportkr.domain.airport.exception.AirportNotFoundException;
import com.airportkr.domain.congestion.presentation.dto.CongestionResponse;
import com.airportkr.domain.congestion.service.dto.KacCongestionInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CongestionServiceTest {

  private KacCongestionService kacCongestionService;
  private IiacCongestionService iiacCongestionService;
  private CongestionService congestionService;

  @BeforeEach
  void setUp() {
    kacCongestionService = mock(KacCongestionService.class);
    iiacCongestionService = mock(IiacCongestionService.class);
    congestionService = new CongestionService(kacCongestionService, iiacCongestionService);
  }

  @Test
  void 김포_김해_제주는_한국공항공사_데이터에서_공항을_고른다() {
    when(kacCongestionService.getAllAirports()).thenReturn(List.of(
        new KacCongestionInfo("GMP", "20:55", 1.0, 2.0, 1.0, 1.0),
        new KacCongestionInfo("PUS", "20:55", 3.0, 3.0, 4.0, 3.0)));

    CongestionResponse response = congestionService.getCongestion("pus");

    assertThat(response.airport()).isEqualTo("PUS");
    assertThat(response.overall().level()).isEqualTo(3);
    assertThat(response.departureHalls()).singleElement()
        .satisfies(hall -> assertThat(hall.stages()).extracting(CongestionResponse.Stage::level).containsExactly(3, 3, 4));
    verifyNoInteractions(iiacCongestionService);
  }

  @Test
  void 인천은_인천공항공사_데이터() {
    CongestionResponse expected = new CongestionResponse("ICN", null, false,
        new CongestionResponse.Overall(1, "원활", 16), List.of(), List.of());
    when(iiacCongestionService.getCongestion()).thenReturn(expected);

    assertThat(congestionService.getCongestion("ICN")).isSameAs(expected);
    verifyNoInteractions(kacCongestionService);
  }

  @Test
  void 없는_공항은_404() {
    assertThatThrownBy(() -> congestionService.getCongestion("XXX")).isInstanceOf(AirportNotFoundException.class);
  }
}
