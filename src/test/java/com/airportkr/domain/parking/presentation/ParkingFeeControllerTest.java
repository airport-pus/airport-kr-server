package com.airportkr.domain.parking.presentation;

import com.airportkr.domain.parking.exception.FeeGroupNotFoundException;
import com.airportkr.domain.parking.presentation.dto.FeeGroupResponse;
import com.airportkr.domain.parking.presentation.dto.ParkingFeeRequest;
import com.airportkr.domain.parking.presentation.dto.ParkingFeeResponse;
import com.airportkr.domain.parking.presentation.dto.value.DayRule;
import com.airportkr.domain.parking.presentation.dto.value.DiscountType;
import com.airportkr.domain.parking.presentation.dto.value.VehicleType;
import com.airportkr.domain.parking.service.ParkingFeeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ParkingFeeController.class)
class ParkingFeeControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private ParkingFeeService parkingFeeService;

  private static ParkingFeeResponse sample() {
    return new ParkingFeeResponse("PUS", "PUS-P1P2", "P1, P2 여객주차장", VehicleType.SMALL,
        LocalDateTime.of(2026, 12, 3, 10, 0), LocalDateTime.of(2026, 12, 3, 12, 0),
        3600, 3600, DiscountType.NONE, 0, 20, false, List.of());
  }

  @Test
  void 요청_본문을_서비스에_넘긴다() throws Exception {
    ParkingFeeRequest expected = new ParkingFeeRequest("PUS-P1P2", VehicleType.SMALL,
        LocalDateTime.of(2026, 12, 3, 10, 0), LocalDateTime.of(2026, 12, 3, 12, 0), null);
    when(parkingFeeService.calculate("pus", expected)).thenReturn(sample());

    mockMvc.perform(post("/api/airports/pus/parking-fee")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"feeGroupId":"PUS-P1P2","vehicleType":"SMALL","entryAt":"2026-12-03T10:00","exitAt":"2026-12-03T12:00"}
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee").value(3600))
        .andExpect(jsonPath("$.feeGroupName").value("P1, P2 여객주차장"))
        .andExpect(jsonPath("$.entryAt").value("2026-12-03T10:00:00"));

    verify(parkingFeeService).calculate("pus", expected);
  }

  @Test
  void 필수값이_없으면_400_INVALID_ARGUMENT() throws Exception {
    mockMvc.perform(post("/api/airports/pus/parking-fee")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"feeGroupId":"PUS-P1P2","entryAt":"2026-12-03T10:00","exitAt":"2026-12-03T12:00"}
                """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errorCode").value("INVALID_ARGUMENT"));
  }

  @Test
  void 알_수_없는_할인이면_400() throws Exception {
    mockMvc.perform(post("/api/airports/pus/parking-fee")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"feeGroupId":"PUS-P1P2","vehicleType":"SMALL","entryAt":"2026-12-03T10:00","exitAt":"2026-12-03T12:00","discount":"VIP"}
                """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errorCode").value("INVALID_ARGUMENT"));
  }

  @Test
  void 시간대가_붙은_시각은_400() throws Exception {
    for (String entryAt : new String[] {"2026-12-03T01:00:00Z", "2026-12-03T01:00:00.000Z", "2026-12-03T10:00:00+09:00"}) {
      mockMvc.perform(post("/api/airports/pus/parking-fee")
              .contentType(MediaType.APPLICATION_JSON)
              .content("""
                  {"feeGroupId":"PUS-P1P2","vehicleType":"SMALL","entryAt":"%s","exitAt":"2026-12-03T12:00"}
                  """.formatted(entryAt)))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.errorCode").value("INVALID_ARGUMENT"));
    }
  }

  @Test
  void 초까지_있는_시각은_허용한다() throws Exception {
    ParkingFeeRequest expected = new ParkingFeeRequest("PUS-P1P2", VehicleType.SMALL,
        LocalDateTime.of(2026, 12, 3, 10, 0, 30), LocalDateTime.of(2026, 12, 3, 12, 0), null);
    when(parkingFeeService.calculate("pus", expected)).thenReturn(sample());

    mockMvc.perform(post("/api/airports/pus/parking-fee")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"feeGroupId":"PUS-P1P2","vehicleType":"SMALL","entryAt":"2026-12-03T10:00:30","exitAt":"2026-12-03T12:00"}
                """))
        .andExpect(status().isOk());
  }

  @Test
  void 요금표_목록() throws Exception {
    when(parkingFeeService.getFeeGroups("pus")).thenReturn(List.of(new FeeGroupResponse(
        "PUS-P1P2", "P1, P2 여객주차장", DayRule.WEEKDAY_HOLIDAY, 20,
        new FeeGroupResponse.Rate(30, 900, 10, 300, 10000, 15000), null)));

    mockMvc.perform(get("/api/airports/pus/parking-fee/groups"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].id").value("PUS-P1P2"))
        .andExpect(jsonPath("$[0].small.maxHoliday").value(15000))
        .andExpect(jsonPath("$[0].large").doesNotExist());
  }

  @Test
  void 서비스_예외는_해당_코드로() throws Exception {
    when(parkingFeeService.calculate(eq("icn"), any())).thenThrow(new FeeGroupNotFoundException());

    mockMvc.perform(post("/api/airports/icn/parking-fee")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"feeGroupId":"PUS-P1P2","vehicleType":"SMALL","entryAt":"2026-12-03T10:00","exitAt":"2026-12-03T12:00"}
                """))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.errorCode").value("FEE_GROUP_NOT_FOUND"));
  }
}
