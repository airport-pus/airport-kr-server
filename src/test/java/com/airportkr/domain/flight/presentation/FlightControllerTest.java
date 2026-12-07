package com.airportkr.domain.flight.presentation;

import com.airportkr.common.exception.ExternalApiException;
import com.airportkr.domain.airport.exception.AirportNotFoundException;
import com.airportkr.domain.flight.domain.FlightStatus;
import com.airportkr.domain.flight.presentation.dto.FlightListResponse;
import com.airportkr.domain.flight.presentation.dto.FlightResponse;
import com.airportkr.domain.flight.presentation.dto.value.FlightType;
import com.airportkr.domain.flight.presentation.dto.value.LineType;
import com.airportkr.domain.flight.service.FlightService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(FlightController.class)
class FlightControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private FlightService flightService;

  private static FlightListResponse sample() {
    FlightResponse flight = new FlightResponse(
        "KE1505", List.of("OZ1505"), "대한항공", LineType.DOMESTIC,
        new FlightResponse.Place("PUS", "부산/김해"), new FlightResponse.Place("CJU", "제주"),
        LocalDateTime.of(2026, 12, 1, 6, 30), LocalDateTime.of(2026, 12, 1, 6, 38),
        FlightStatus.GATE_CHANGED, "탑승구 변경", "게이트변경", "31", null);
    return new FlightListResponse("PUS", FlightType.DEPARTURE, LocalDateTime.of(2026, 12, 1, 9, 0), false, List.of(flight));
  }

  @Test
  void 파라미터를_서비스에_넘긴다() throws Exception {
    when(flightService.getFlights("pus", FlightType.DEPARTURE, LineType.DOMESTIC, null, null, LocalTime.of(9, 30)))
        .thenReturn(sample());

    mockMvc.perform(get("/api/airports/pus/flights")
            .param("type", "DEPARTURE")
            .param("line", "DOMESTIC")
            .param("from", "09:30"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.airport").value("PUS"))
        .andExpect(jsonPath("$.partial").value(false))
        .andExpect(jsonPath("$.flights[0].flightNumber").value("KE1505"))
        .andExpect(jsonPath("$.flights[0].codeshareFlightNumbers[0]").value("OZ1505"))
        .andExpect(jsonPath("$.flights[0].origin.code").value("PUS"))
        .andExpect(jsonPath("$.flights[0].scheduledAt").value("2026-12-01T06:30:00"))
        .andExpect(jsonPath("$.flights[0].status").value("GATE_CHANGED"))
        .andExpect(jsonPath("$.flights[0].statusLabel").value("탑승구 변경"))
        .andExpect(jsonPath("$.flights[0].statusText").value("게이트변경"));

    verify(flightService).getFlights("pus", FlightType.DEPARTURE, LineType.DOMESTIC, null, null, LocalTime.of(9, 30));
  }

  @Test
  void type이_없으면_400_NULL_VALUE() throws Exception {
    mockMvc.perform(get("/api/airports/pus/flights"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errorCode").value("NULL_VALUE"));
  }

  @Test
  void type이_잘못되면_400_TYPE_MISMATCH() throws Exception {
    mockMvc.perform(get("/api/airports/pus/flights").param("type", "departure"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errorCode").value("TYPE_MISMATCH"));
  }

  @Test
  void 지원하지_않는_공항은_404() throws Exception {
    when(flightService.getFlights(any(), any(), any(), any(), any(), any())).thenThrow(new AirportNotFoundException());

    mockMvc.perform(get("/api/airports/tae/flights").param("type", "DEPARTURE"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.errorCode").value("AIRPORT_NOT_FOUND"));
  }

  @Test
  void 외부_API_실패는_502() throws Exception {
    when(flightService.getFlights(any(), any(), any(), any(), any(), any()))
        .thenThrow(new ExternalApiException("/x", "SERVICE_KEY_IS_NOT_REGISTERED_ERROR"));

    mockMvc.perform(get("/api/airports/icn/flights").param("type", "ARRIVAL"))
        .andExpect(status().isBadGateway())
        .andExpect(jsonPath("$.errorCode").value("EXTERNAL_API_ERROR"));
  }
}
