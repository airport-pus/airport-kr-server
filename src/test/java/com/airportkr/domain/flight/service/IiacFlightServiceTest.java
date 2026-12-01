package com.airportkr.domain.flight.service;

import com.airportkr.common.client.DataGoKrClient;
import com.airportkr.common.config.ApiProperties;
import com.airportkr.common.exception.ExternalApiException;
import com.airportkr.domain.airport.domain.Terminal;
import com.airportkr.domain.flight.domain.Flight;
import com.airportkr.domain.flight.presentation.dto.value.FlightType;
import com.airportkr.domain.flight.presentation.dto.value.LineType;
import com.airportkr.domain.flight.service.dto.FlightFetchResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.RequestMatcher;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.test.web.client.response.DefaultResponseCreator;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import java.net.SocketTimeoutException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class IiacFlightServiceTest {

  private static final String BASE = "https://apis.data.go.kr";
  private static final String T1_DEPARTURES = BASE + "/B551177/statusOfPaxFltDeOdpnT1/getPaxFltDeparturesDeOdpT1?";
  private static final String T2_DEPARTURES = BASE + "/B551177/statusOfPaxFltDeOdpT2/getPaxFltDeparturesDeOdpT2?";
  private static final String T1_ARRIVALS = BASE + "/B551177/statusOfPaxFltDeOdpnT1/getPaxFltArrivalsDeOdpT1?";
  private static final String T2_ARRIVALS = BASE + "/B551177/statusOfPaxFltDeOdpT2/getPaxFltArrivalsDeOdpT2?";
  private static final LocalDate DATE = LocalDate.of(2026, 12, 1);

  private MockRestServiceServer server;
  private IiacFlightService iiacFlightService;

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
    iiacFlightService = new IiacFlightService(dataGoKrClient);
  }

  private static String page(String... items) {
    return """
        {"response":{"header":{"resultCode":"00","resultMsg":"NORMAL SERVICE."},
         "body":{"items":[%s],"totalCount":%d,"pageNo":1,"numOfRows":100}}}
        """.formatted(String.join(",", items), items.length);
  }

  private static String item(String flightId, String codeshare, String masterFlightId, String schedule, String estimated) {
    String master = masterFlightId == null ? "null" : "\"" + masterFlightId + "\"";
    return """
        {"fid":"%s","flightId":"%s","codeshare":"%s","masterFlightId":%s,"airline":"아시아나항공","airport":"후쿠오카",
         "airportCode":"FUK","scheduleDatetime":"%s","estimatedDatetime":"%s","remark":"출발","gateNumber":"251",
         "terminalId":"P03","typeOfFlight":"I"}
        """.formatted(flightId + schedule, flightId, codeshare, master, schedule, estimated);
  }

  private static DefaultResponseCreator ok(String body) {
    return withSuccess(body, MediaType.APPLICATION_JSON);
  }

  private static DefaultResponseCreator forbidden() {
    return withStatus(HttpStatus.FORBIDDEN).contentType(MediaType.APPLICATION_JSON)
        .body("{\"OpenAPI_ServiceResponse\":{\"cmmMsgHeader\":{\"errMsg\":\"SERVICE_KEY_IS_NOT_REGISTERED_ERROR\"}}}");
  }

  private static ResponseCreator timeout() {
    return request -> {
      throw new SocketTimeoutException("Read timed out");
    };
  }

  private static RequestMatcher scheduledBased(boolean expected) {
    return request -> assertThat(request.getURI().getRawQuery().contains("searchdtCode=S")).isEqualTo(expected);
  }

  // 터미널마다 기본 조회(E)와 예정 기준 조회(S) 두 번 호출한다. 같은 응답을 두 번 준다.
  private void respondTwice(String url, ResponseCreator response) {
    server.expect(ExpectedCount.times(2), requestTo(startsWith(url))).andRespond(response);
  }

  @Test
  void T1과_T2를_합치고_터미널을_붙인다() {
    respondTwice(T1_DEPARTURES, ok(page(item("KE123", "Master", null, "202612010900", "202612010905"))));
    respondTwice(T2_DEPARTURES, ok(page(item("OZ132", "Master", null, "202612010610", "202612010607"))));

    FlightFetchResult result = iiacFlightService.getFlights(FlightType.DEPARTURE, DATE);

    assertThat(result.partial()).isFalse();
    assertThat(result.flights()).extracting(Flight::flightNumber).containsExactlyInAnyOrder("KE123", "OZ132");
    Flight t1 = result.flights().stream().filter(flight -> flight.flightNumber().equals("KE123")).findFirst().orElseThrow();
    Flight t2 = result.flights().stream().filter(flight -> flight.flightNumber().equals("OZ132")).findFirst().orElseThrow();
    assertThat(t1.terminal()).isEqualTo(Terminal.T1);
    assertThat(t2.terminal()).isEqualTo(Terminal.T2);
    assertThat(t2.scheduledAt()).isEqualTo(LocalDateTime.of(2026, 12, 1, 6, 10));
    assertThat(t2.estimatedAt()).isEqualTo(LocalDateTime.of(2026, 12, 1, 6, 7));
    assertThat(t2.line()).isEqualTo(LineType.INTERNATIONAL);
    assertThat(t2.originCode()).isEqualTo("ICN");
    assertThat(t2.originName()).isEqualTo("인천");
    assertThat(t2.destinationCode()).isEqualTo("FUK");
    assertThat(t2.destinationName()).isEqualTo("후쿠오카");
    assertThat(t2.gate()).isEqualTo("251");
    assertThat(t2.statusLabel()).isEqualTo("출발");
    server.verify();
  }

  @Test
  void 오늘_날짜로_조회한다() {
    server.expect(ExpectedCount.times(4), request -> assertThat(request.getURI().getRawQuery()).contains("searchDate=20261201"))
        .andRespond(ok(page()));

    iiacFlightService.getFlights(FlightType.DEPARTURE, DATE);

    server.verify();
  }

  @Test
  void 자정을_넘겨_지연된_오늘_편은_예정_기준_조회로_가져온다() {
    respondTwice(T1_DEPARTURES, ok(page()));
    server.expect(requestTo(startsWith(T2_DEPARTURES))).andExpect(scheduledBased(false))
        .andRespond(ok(page(item("OZ132", "Master", null, "202612010610", "202612010607"))));
    server.expect(requestTo(startsWith(T2_DEPARTURES))).andExpect(scheduledBased(true))
        .andRespond(ok(page(
            item("OZ132", "Master", null, "202612010610", "202612010607"),
            item("KE901", "Master", null, "202612012330", "202612020040"))));

    FlightFetchResult result = iiacFlightService.getFlights(FlightType.DEPARTURE, DATE);

    assertThat(result.flights()).extracting(Flight::flightNumber).containsExactlyInAnyOrder("OZ132", "KE901");
    assertThat(result.partial()).isFalse();
  }

  @Test
  void Slave를_Master에_묶는다() {
    respondTwice(T1_DEPARTURES, ok(page()));
    respondTwice(T2_DEPARTURES, ok(page(
        item("OZ132", "Master", null, "202612010610", "202612010607"),
        item("EY8457", "Slave", "OZ132", "202612010610", "202612010607"),
        item("NH6962", "Slave", "OZ132", "202612010610", "202612010607"))));

    FlightFetchResult result = iiacFlightService.getFlights(FlightType.DEPARTURE, DATE);

    assertThat(result.flights()).extracting(Flight::flightNumber).containsExactly("OZ132");
    assertThat(result.flights().get(0).codeshareFlightNumbers()).containsExactly("EY8457", "NH6962");
  }

  @Test
  void T1이_403이면_T2만_돌려주고_partial() {
    respondTwice(T1_DEPARTURES, forbidden());
    respondTwice(T2_DEPARTURES, ok(page(item("OZ132", "Master", null, "202612010610", "202612010607"))));

    FlightFetchResult result = iiacFlightService.getFlights(FlightType.DEPARTURE, DATE);

    assertThat(result.flights()).extracting(Flight::flightNumber).containsExactly("OZ132");
    assertThat(result.partial()).isTrue();
  }

  @Test
  void 둘_다_실패하면_예외() {
    respondTwice(T1_DEPARTURES, forbidden());
    respondTwice(T2_DEPARTURES, forbidden());

    assertThatThrownBy(() -> iiacFlightService.getFlights(FlightType.DEPARTURE, DATE))
        .isInstanceOf(ExternalApiException.class);
  }

  @Test
  void T1은_403이고_T2는_시간초과면_504() {
    respondTwice(T1_DEPARTURES, forbidden());
    server.expect(ExpectedCount.manyTimes(), requestTo(startsWith(T2_DEPARTURES))).andRespond(timeout());

    assertThatThrownBy(() -> iiacFlightService.getFlights(FlightType.DEPARTURE, DATE))
        .isInstanceOfSatisfying(ExternalApiException.class,
            exception -> assertThat(exception.getStatus()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT));
  }

  @Test
  void 전날_예정_도착편을_포함한다() {
    respondTwice(T1_ARRIVALS, ok(page()));
    server.expect(requestTo(startsWith(T2_ARRIVALS))).andExpect(scheduledBased(false))
        .andRespond(ok(page(item("LJ384", "Master", "", "202611302350", "202612010030"))));
    server.expect(requestTo(startsWith(T2_ARRIVALS))).andExpect(scheduledBased(true))
        .andRespond(ok(page()));

    FlightFetchResult result = iiacFlightService.getFlights(FlightType.ARRIVAL, DATE);

    assertThat(result.flights()).hasSize(1);
    Flight flight = result.flights().get(0);
    assertThat(flight.scheduledAt()).isEqualTo(LocalDateTime.of(2026, 11, 30, 23, 50));
    assertThat(flight.estimatedAt()).isEqualTo(LocalDateTime.of(2026, 12, 1, 0, 30));
    assertThat(flight.originCode()).isEqualTo("FUK");
    assertThat(flight.destinationCode()).isEqualTo("ICN");
  }
}
