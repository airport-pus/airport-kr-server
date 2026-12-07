package com.airportkr.domain.congestion.service;

import com.airportkr.common.client.DataGoKrClient;
import com.airportkr.common.config.ApiProperties;
import com.airportkr.common.exception.ExternalApiException;
import com.airportkr.domain.airport.domain.Terminal;
import com.airportkr.domain.congestion.presentation.dto.CongestionResponse;
import com.airportkr.domain.congestion.service.dto.IiacCongestionInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class IiacCongestionServiceTest {

  private static final String BASE = "https://apis.data.go.kr";
  private static final String T1 = BASE + "/B551177/statusOfDepartureCongestion/getDepartureCongestion?";
  private static final String T2 = BASE + "/B551177/statusOfDepartureCongestionT2/getDepartureCongestionT2?";
  private static final LocalTime NOW = LocalTime.of(20, 59);

  private MockRestServiceServer server;
  private IiacCongestionService iiacCongestionService;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder();
    server = MockRestServiceServer.bindTo(builder).ignoreExpectOrder(true).build();

    ApiProperties apiProperties = new ApiProperties();
    apiProperties.setBaseUrl(BASE);
    apiProperties.setServiceKey("test-key");
    apiProperties.setConnectTimeout(Duration.ofSeconds(3));
    apiProperties.setReadTimeout(Duration.ofSeconds(10));

    DataGoKrClient dataGoKrClient = new DataGoKrClient(builder.build(), apiProperties, JsonMapper.builder().build());
    iiacCongestionService = new IiacCongestionService(dataGoKrClient);
  }

  private static IiacCongestionInfo gate(String gateId, String terminalId, String waitTime, String waitLength,
                                         String operatingTime) {
    return new IiacCongestionInfo(gateId, terminalId, waitTime, waitLength, "20261207205800", operatingTime);
  }

  // 2026-12-07 20:58 실제 응답. 운영이 끝난 출국장(2·4번)과 운영시간이 빈 출국장(1·6번)도 대기시간이 온다.
  private static final List<IiacCongestionInfo> T1_ITEMS = List.of(
      gate("DG1_E", "P01", "6", "0", ""),
      gate("DG1_W", "P01", "7", "0", ""),
      gate("DG2_E", "P01", "6", "1", "06:00~19:00"),
      gate("DG2_W", "P01", "3", "1", "06:00~19:00"),
      gate("DG3_E", "P01", "22", "103", "00:00~24:00"),
      gate("DG3_W", "P01", "27", "163", "00:00~24:00"),
      gate("DG4_E", "P01", "6", "1", "06:30~20:00"),
      gate("DG4_W", "P01", "6", "1", "06:30~20:00"),
      gate("DG5_E", "P01", "7", "56", "05:00~22:00"),
      gate("DG5_W", "P01", "9", "50", "05:00~22:00"),
      gate("DG6_E", "P01", "6", "0", ""),
      gate("DG6_W", "P01", "6", "0", ""));

  private static final List<IiacCongestionInfo> T2_ITEMS = List.of(
      gate("DG1_A", "P03", "6", "43", "00:00~24:00"),
      gate("DG1_B", "P03", "7", "46", "00:00~24:00"),
      gate("DG1_C", "P03", "6", "45", "00:00~24:00"),
      gate("DG1_D", "P03", "6", "44", "00:00~24:00"),
      gate("DG2_A", "P03", "0", "0", ""),
      gate("DG2_B", "P03", "0", "0", ""),
      gate("DG2_C", "P03", "0", "0", ""),
      gate("DG2_D", "P03", "0", "0", ""));

  @Test
  void 운영시간_안의_출국장만_레벨을_매기고_나머지는_미운영() {
    CongestionResponse response = IiacCongestionService.toResponse(T1_ITEMS, T2_ITEMS, NOW);

    assertThat(response.departureHalls()).hasSize(20);
    assertThat(response.departureHalls()).filteredOn(hall -> hall.level() > 0)
        .extracting(CongestionResponse.DepartureHall::id)
        .containsExactly("T1-DG3_E", "T1-DG3_W", "T1-DG5_E", "T1-DG5_W", "T2-DG1_A", "T2-DG1_B", "T2-DG1_C", "T2-DG1_D");
    assertThat(response.departureHalls().get(4)).isEqualTo(new CongestionResponse.DepartureHall(
        "T1-DG3_E", "출국장 3 동편", Terminal.T1, 2, "보통", 22, 103, "00:00~24:00", List.of()));
    assertThat(response.departureHalls().get(2)).isEqualTo(new CongestionResponse.DepartureHall(
        "T1-DG2_E", "출국장 2 동편", Terminal.T1, 0, "미운영", null, null, "06:00~19:00", List.of()));
    assertThat(response.departureHalls().get(0).operatingHours()).isNull();
    assertThat(response.departureHalls()).allSatisfy(hall -> assertThat(hall.stages()).isEmpty());
  }

  @Test
  void 터미널은_평균_공항_전체는_높은_터미널() {
    CongestionResponse response = IiacCongestionService.toResponse(T1_ITEMS, T2_ITEMS, NOW);

    // T1 (22 + 27 + 7 + 9) / 4 = 16.25, T2 (6 + 7 + 6 + 6) / 4 = 6.25
    assertThat(response.terminals()).containsExactly(
        new CongestionResponse.TerminalCongestion(Terminal.T1, 1, "원활", 16),
        new CongestionResponse.TerminalCongestion(Terminal.T2, 1, "원활", 6));
    assertThat(response.overall()).isEqualTo(new CongestionResponse.Overall(1, "원활", 16));
    assertThat(response.updatedAt()).isEqualTo(LocalDateTime.of(2026, 12, 7, 20, 58));
    assertThat(response.partial()).isFalse();
  }

  @Test
  void 공항_전체는_레벨이_높은_터미널을_따른다() {
    List<IiacCongestionInfo> busyT2 = List.of(gate("DG1_A", "P03", "45", "300", "00:00~24:00"));

    CongestionResponse response = IiacCongestionService.toResponse(T1_ITEMS, busyT2, NOW);

    assertThat(response.overall()).isEqualTo(new CongestionResponse.Overall(3, "혼잡", 45));
  }

  @Test
  void 모두_미운영이면_터미널과_전체는_레벨_0() {
    CongestionResponse response = IiacCongestionService.toResponse(
        List.of(gate("DG2_E", "P01", "6", "1", "06:00~19:00")), List.of(gate("DG2_A", "P03", "0", "0", "")), NOW);

    assertThat(response.terminals()).containsExactly(
        new CongestionResponse.TerminalCongestion(Terminal.T1, 0, "미운영", null),
        new CongestionResponse.TerminalCongestion(Terminal.T2, 0, "미운영", null));
    assertThat(response.overall()).isEqualTo(new CongestionResponse.Overall(0, "미운영", null));
  }

  @Test
  void 운영시간_판정() {
    assertThat(IiacCongestionService.isOperating("06:00~19:00", LocalTime.of(6, 0))).isTrue();
    assertThat(IiacCongestionService.isOperating("06:00~19:00", LocalTime.of(18, 59))).isTrue();
    assertThat(IiacCongestionService.isOperating("06:00~19:00", LocalTime.of(19, 0))).isFalse();
    assertThat(IiacCongestionService.isOperating("06:00~19:00", LocalTime.of(5, 59))).isFalse();
    assertThat(IiacCongestionService.isOperating("00:00~24:00", LocalTime.of(23, 59))).isTrue();
    assertThat(IiacCongestionService.isOperating("00:00~24:00", LocalTime.of(0, 0))).isTrue();
    assertThat(IiacCongestionService.isOperating("22:00~06:00", LocalTime.of(23, 0))).isTrue();
    assertThat(IiacCongestionService.isOperating("22:00~06:00", LocalTime.of(5, 0))).isTrue();
    assertThat(IiacCongestionService.isOperating("22:00~06:00", LocalTime.of(12, 0))).isFalse();
    assertThat(IiacCongestionService.isOperating("05:00 ~ 22:00",LocalTime.of(12, 0))).isTrue();
    assertThat(IiacCongestionService.isOperating(null, LocalTime.of(12, 0))).isFalse();
    assertThat(IiacCongestionService.isOperating("상시", LocalTime.of(12, 0))).isFalse();
  }

  @Test
  void 운영_중이어도_대기시간이_비면_미운영() {
    CongestionResponse response = IiacCongestionService.toResponse(
        List.of(gate("DG3_E", "P01", "", "10", "00:00~24:00")), List.of(), NOW);

    assertThat(response.departureHalls().get(0).level()).isZero();
  }

  @Test
  void 출국장_이름() {
    assertThat(IiacCongestionService.gateName(Terminal.T1, "DG3_E")).isEqualTo("출국장 3 동편");
    assertThat(IiacCongestionService.gateName(Terminal.T1, "DG6_W")).isEqualTo("출국장 6 서편");
    assertThat(IiacCongestionService.gateName(Terminal.T2, "DG2_C")).isEqualTo("출국장 2 C");
    assertThat(IiacCongestionService.gateName(Terminal.T2, "NEW_GATE")).isEqualTo("NEW_GATE");
  }

  private static String page(String... items) {
    return """
        {"response":{"header":{"resultCode":"00","resultMsg":"NORMAL SERVICE."},
         "body":{"numOfRows":100,"pageNo":1,"totalCount":%d,"items":[%s]}}}
        """.formatted(items.length, String.join(",", items));
  }

  private static String item(String gateId, String terminalId, String waitTime) {
    return """
        {"gateId":"%s","terminalId":"%s","waitTime":"%s","waitLength":"10","occurtime":"20261207205800",
         "operatingTime":"00:00~24:00","tmp1":" ","tmp2":" ","tmp3":" "}
        """.formatted(gateId, terminalId, waitTime);
  }

  @Test
  void T1과_T2를_합친다() {
    server.expect(requestTo(startsWith(T1))).andRespond(withSuccess(page(item("DG3_E", "P01", "22")), MediaType.APPLICATION_JSON));
    server.expect(requestTo(startsWith(T2))).andRespond(withSuccess(page(item("DG1_A", "P03", "6")), MediaType.APPLICATION_JSON));

    CongestionResponse response = iiacCongestionService.getCongestion();

    assertThat(response.departureHalls()).extracting(CongestionResponse.DepartureHall::id).containsExactly("T1-DG3_E", "T2-DG1_A");
    assertThat(response.departureHalls()).extracting(CongestionResponse.DepartureHall::waitMinutes).containsExactly(22, 6);
    assertThat(response.partial()).isFalse();
    server.verify();
  }

  @Test
  void 한쪽만_실패하면_남은_쪽과_partial() {
    server.expect(requestTo(startsWith(T1))).andRespond(withStatus(HttpStatus.FORBIDDEN).contentType(MediaType.TEXT_PLAIN).body("Forbidden"));
    server.expect(requestTo(startsWith(T2))).andRespond(withSuccess(page(item("DG1_A", "P03", "6")), MediaType.APPLICATION_JSON));

    CongestionResponse response = iiacCongestionService.getCongestion();

    assertThat(response.partial()).isTrue();
    assertThat(response.terminals()).extracting(CongestionResponse.TerminalCongestion::terminal).containsExactly(Terminal.T2);
    assertThat(response.overall().waitMinutes()).isEqualTo(6);
  }

  @Test
  void 둘_다_실패하면_예외() {
    server.expect(requestTo(startsWith(T1))).andRespond(withStatus(HttpStatus.FORBIDDEN).contentType(MediaType.TEXT_PLAIN).body("Forbidden"));
    server.expect(requestTo(startsWith(T2))).andRespond(withStatus(HttpStatus.FORBIDDEN).contentType(MediaType.TEXT_PLAIN).body("Forbidden"));

    assertThatThrownBy(() -> iiacCongestionService.getCongestion()).isInstanceOf(ExternalApiException.class);
  }
}
