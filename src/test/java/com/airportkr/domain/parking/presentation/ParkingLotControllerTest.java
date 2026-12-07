package com.airportkr.domain.parking.presentation;

import com.airportkr.common.exception.ExternalApiException;
import com.airportkr.domain.airport.exception.AirportNotFoundException;
import com.airportkr.domain.parking.presentation.dto.ParkingLotListResponse;
import com.airportkr.domain.parking.presentation.dto.ParkingLotResponse;
import com.airportkr.domain.parking.presentation.dto.value.ParkingStatus;
import com.airportkr.domain.parking.service.ParkingLotService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ParkingLotController.class)
class ParkingLotControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private ParkingLotService parkingLotService;

  @Test
  void 주차장_현황을_돌려준다() throws Exception {
    when(parkingLotService.getParkingLots("gmp")).thenReturn(new ParkingLotListResponse("GMP",
        LocalDateTime.of(2026, 12, 2, 22, 40, 3),
        List.of(new ParkingLotResponse("GMP-DOM1", "국내선 제1주차장", null, "GMP-DOMESTIC", 2279, 1620, 659, 71.1,
            ParkingStatus.SMOOTH, "원활"))));

    mockMvc.perform(get("/api/airports/gmp/parking-lots"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.airport").value("GMP"))
        .andExpect(jsonPath("$.updatedAt").value("2026-12-02T22:40:03"))
        .andExpect(jsonPath("$.parkingLots[0].id").value("GMP-DOM1"))
        .andExpect(jsonPath("$.parkingLots[0].feeGroupId").value("GMP-DOMESTIC"))
        .andExpect(jsonPath("$.parkingLots[0].availableSpaces").value(659))
        .andExpect(jsonPath("$.parkingLots[0].occupancyRate").value(71.1))
        .andExpect(jsonPath("$.parkingLots[0].status").value("SMOOTH"))
        .andExpect(jsonPath("$.parkingLots[0].statusLabel").value("원활"));
  }

  @Test
  void 없는_공항은_404() throws Exception {
    when(parkingLotService.getParkingLots("xxx")).thenThrow(new AirportNotFoundException());

    mockMvc.perform(get("/api/airports/xxx/parking-lots"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.errorCode").value("AIRPORT_NOT_FOUND"));
  }

  @Test
  void 외부_오류는_502() throws Exception {
    when(parkingLotService.getParkingLots("icn")).thenThrow(new ExternalApiException("/parking", "SERVICE ERROR"));

    mockMvc.perform(get("/api/airports/icn/parking-lots"))
        .andExpect(status().isBadGateway())
        .andExpect(jsonPath("$.errorCode").value("EXTERNAL_API_ERROR"));
  }
}
