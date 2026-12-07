package com.airportkr.domain.parking.service;

import com.airportkr.common.client.DataGoKrClient;
import com.airportkr.common.config.ApiProperties;
import com.airportkr.domain.parking.service.dto.ParkingLotStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class IiacParkingLotServiceTest {

  private static final String BASE = "https://apis.data.go.kr";
  private static final String PARKING = BASE + "/B551177/StatusOfParking/getTrackingParking?";

  private MockRestServiceServer server;
  private IiacParkingLotService iiacParkingLotService;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder();
    server = MockRestServiceServer.bindTo(builder).build();

    ApiProperties apiProperties = new ApiProperties();
    apiProperties.setBaseUrl(BASE);
    apiProperties.setServiceKey("test-key");
    apiProperties.setConnectTimeout(Duration.ofSeconds(3));
    apiProperties.setReadTimeout(Duration.ofSeconds(10));

    DataGoKrClient dataGoKrClient = new DataGoKrClient(builder.build(), apiProperties, JsonMapper.builder().build());
    iiacParkingLotService = new IiacParkingLotService(dataGoKrClient);
  }

  private static String page(String... items) {
    return """
        {"response":{"header":{"resultCode":"00","resultMsg":"NORMAL SERVICE."},
         "body":{"numOfRows":100,"pageNo":1,"totalCount":%d,"items":[%s]}}}
        """.formatted(items.length, String.join(",", items));
  }

  // 2026-12-02 실제 응답 형식 (숫자도 문자열로 온다)
  private static String item(String floor, String parking, String parkingarea, String datetm) {
    return """
        {"floor":"%s","parking":"%s","parkingarea":"%s","datetm":"%s"}
        """.formatted(floor, parking, parkingarea, datetm);
  }

  @Test
  void 문자열_숫자와_기준_시각을_변환한다() {
    server.expect(requestTo(startsWith(PARKING)))
        .andRespond(withSuccess(page(
            item("T1 단기주차장지하1층", "359", "520", "20261202223938.000"),
            item("T2 장기 주차장", "3750.0", "4404", "20261202223942.000")), MediaType.APPLICATION_JSON));

    assertThat(iiacParkingLotService.getParkingLots()).containsExactly(
        new ParkingLotStatus("T1 단기주차장지하1층", 359, 520, null, LocalDateTime.of(2026, 12, 2, 22, 39, 38)),
        new ParkingLotStatus("T2 장기 주차장", 3750, 4404, null, LocalDateTime.of(2026, 12, 2, 22, 39, 42)));
  }

  @Test
  void 전체_면수가_0인_미운영_구역과_숫자가_아닌_항목은_뺀다() {
    server.expect(requestTo(startsWith(PARKING)))
        .andRespond(withSuccess(page(
            item("T1 장기 P3 주차장", "0", "0", "20261202223940.000"),
            item("T1 P5 예약주차장", "", "1276", "20261202223940.000"),
            item("T2 예약 주차장", "2113", "2603", "잘못된시각")), MediaType.APPLICATION_JSON));

    assertThat(iiacParkingLotService.getParkingLots()).containsExactly(
        new ParkingLotStatus("T2 예약 주차장", 2113, 2603, null, null));
  }
}
