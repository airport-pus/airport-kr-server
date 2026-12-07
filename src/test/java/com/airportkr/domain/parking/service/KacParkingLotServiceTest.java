package com.airportkr.domain.parking.service;

import com.airportkr.common.client.DataGoKrClient;
import com.airportkr.common.config.ApiProperties;
import com.airportkr.common.exception.ExternalApiException;
import com.airportkr.domain.airport.domain.Airport;
import com.airportkr.domain.parking.service.dto.ParkingLotStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class KacParkingLotServiceTest {

  private static final String BASE = "https://apis.data.go.kr";
  private static final String PARKING = BASE + "/B551178/parking-congestion/info?";

  private MockRestServiceServer server;
  private KacParkingLotService kacParkingLotService;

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
    kacParkingLotService = new KacParkingLotService(dataGoKrClient);
  }

  private static String page(String... items) {
    return """
        {"response":{"header":{"resultCode":"00","resultMsg":"NORMAL SERVICE."},
         "body":{"numOfRows":100,"pageNo":1,"totalCount":%d,"items":{"item":[%s]}}}}
        """.formatted(items.length, String.join(",", items));
  }

  // 2026-12-02 실제 응답 형식 (대수가 실수로 온다)
  private static String item(String name, String congestion, String occupied, String total) {
    return """
        {"airportKor":"김해국제공항","airportEng":"GIMHAE INTERNATIONAL AIRPORT","parkingAirportCodeName":"%s",
         "parkingCongestionDegree":"93.6%%","parkingCongestion":"%s","parkingOccupiedSpace":%s,"parkingTotalSpace":%s,
         "sysGetdate":"2026-12-02","sysGettime":"22:40:03"}
        """.formatted(name, congestion, occupied, total);
  }

  @Test
  void 공항_코드로_조회하고_변환한다() {
    server.expect(requestTo(startsWith(PARKING)))
        .andExpect(request -> assertThat(request.getURI().getRawQuery()).contains("schAirportCode=PUS"))
        .andRespond(withSuccess(page(
            item("P1 여객주차장", "원활", "1653.0", "2005.0"),
            item("P2 여객주차장", "혼잡", "2296", "2453")), MediaType.APPLICATION_JSON));

    List<ParkingLotStatus> lots = kacParkingLotService.getParkingLots(Airport.PUS);

    assertThat(lots).containsExactly(
        new ParkingLotStatus("P1 여객주차장", 1653, 2005, "원활", LocalDateTime.of(2026, 12, 2, 22, 40, 3)),
        new ParkingLotStatus("P2 여객주차장", 2296, 2453, "혼잡", LocalDateTime.of(2026, 12, 2, 22, 40, 3)));
    server.verify();
  }

  @Test
  void 대수가_없거나_전체_면수가_0이면_뺀다() {
    server.expect(requestTo(startsWith(PARKING)))
        .andRespond(withSuccess(page(
            item("P1 여객주차장", "원활", "null", "2005.0"),
            item("P2 여객주차장", "원활", "0", "0"),
            item("P3 여객(화물)", "혼잡", "804.0", "878.0")), MediaType.APPLICATION_JSON));

    assertThat(kacParkingLotService.getParkingLots(Airport.PUS))
        .extracting(ParkingLotStatus::sourceName)
        .containsExactly("P3 여객(화물)");
  }

  @Test
  void 외부_오류는_그대로_던진다() {
    server.expect(requestTo(startsWith(PARKING)))
        .andRespond(withStatus(HttpStatus.FORBIDDEN).contentType(MediaType.TEXT_PLAIN).body("Forbidden"));

    assertThatThrownBy(() -> kacParkingLotService.getParkingLots(Airport.PUS))
        .isInstanceOf(ExternalApiException.class);
  }
}
