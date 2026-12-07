package com.airportkr.domain.congestion.presentation;

import com.airportkr.common.exception.ExternalApiException;
import com.airportkr.domain.airport.domain.Terminal;
import com.airportkr.domain.airport.exception.AirportNotFoundException;
import com.airportkr.domain.congestion.presentation.dto.CongestionResponse;
import com.airportkr.domain.congestion.service.CongestionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CongestionController.class)
class CongestionControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private CongestionService congestionService;

  @Test
  void 혼잡도를_돌려준다() throws Exception {
    when(congestionService.getCongestion("icn")).thenReturn(new CongestionResponse("ICN",
        LocalDateTime.of(2026, 12, 7, 20, 58), false,
        new CongestionResponse.Overall(1, "원활", 16),
        List.of(new CongestionResponse.TerminalCongestion(Terminal.T1, 1, "원활", 16)),
        List.of(
            new CongestionResponse.DepartureHall("T1-DG3_E", "출국장 3 동편", Terminal.T1, 2, "보통", 22, 103, "00:00~24:00", null),
            new CongestionResponse.DepartureHall("T1-DG2_E", "출국장 2 동편", Terminal.T1, 0, "미운영", null, null, "06:00~19:00",
                null))));

    mockMvc.perform(get("/api/airports/icn/congestion"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.airport").value("ICN"))
        .andExpect(jsonPath("$.updatedAt").value("2026-12-07T20:58:00"))
        .andExpect(jsonPath("$.overall.level").value(1))
        .andExpect(jsonPath("$.overall.waitMinutes").value(16))
        .andExpect(jsonPath("$.terminals[0].terminal").value("T1"))
        .andExpect(jsonPath("$.departureHalls[0].name").value("출국장 3 동편"))
        .andExpect(jsonPath("$.departureHalls[0].waitingCount").value(103))
        .andExpect(jsonPath("$.departureHalls[0].stages").isArray())
        .andExpect(jsonPath("$.departureHalls[0].stages").isEmpty())
        .andExpect(jsonPath("$.departureHalls[1].label").value("미운영"))
        .andExpect(jsonPath("$.departureHalls[1].waitMinutes").value(nullValue()));
  }

  @Test
  void 없는_공항은_404() throws Exception {
    when(congestionService.getCongestion("xxx")).thenThrow(new AirportNotFoundException());

    mockMvc.perform(get("/api/airports/xxx/congestion"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.errorCode").value("AIRPORT_NOT_FOUND"));
  }

  @Test
  void 외부_오류는_502() throws Exception {
    when(congestionService.getCongestion("gmp")).thenThrow(new ExternalApiException("/congestion", "SERVICE ERROR"));

    mockMvc.perform(get("/api/airports/gmp/congestion"))
        .andExpect(status().isBadGateway())
        .andExpect(jsonPath("$.errorCode").value("EXTERNAL_API_ERROR"));
  }
}
