package com.airportkr.domain.flight.service;

import com.airportkr.common.client.DataGoKrClient;
import com.airportkr.common.config.ApiProperties;
import com.airportkr.domain.airport.domain.Airport;
import com.airportkr.domain.flight.domain.Flight;
import com.airportkr.domain.flight.presentation.dto.value.FlightType;
import com.airportkr.domain.flight.presentation.dto.value.LineType;
import com.airportkr.domain.flight.service.dto.FlightFetchResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.RequestMatcher;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class KacFlightServiceTest {

  private static final String BASE = "https://apis.data.go.kr";
  private static final String INFO = BASE + "/B551178/flight-status/info?";
  private static final String DEPART = BASE + "/B551178/flight-status/depart?";
  private static final String ARRIVAL = BASE + "/B551178/flight-status/arrival?";
  private static final LocalDate DATE = LocalDate.of(2026, 12, 1);

  private MockRestServiceServer server;
  private KacFlightService kacFlightService;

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
    kacFlightService = new KacFlightService(dataGoKrClient, new KacCodeshareService(dataGoKrClient));
  }

  private static String page(String... items) {
    return """
        {"response":{"header":{"resultCode":"00","resultMsg":"NORMAL SERVICE."},
         "body":{"items":{"item":[%s]},"totalCount":%d,"pageNo":1,"numOfRows":100}}}
        """.formatted(String.join(",", items), items.length);
  }

  private static String info(String airFln, String std, String etd, String io, String city, String boardingKor, String arrivedKor) {
    return """
        {"airFln":"%s","airlineKorean":"대한항공","std":"%s","etd":"%s","io":"%s","line":"국내","gate":"31",
         "rmkKor":"출발","city":"%s","airport":"PUS","boardingKor":"%s","arrivedKor":"%s"}
        """.formatted(airFln, std, etd, io, city, boardingKor, arrivedKor);
  }

  private static RequestMatcher rawQueryContains(String... parts) {
    return request -> {
      String raw = request.getURI().getRawQuery();
      for (String part : parts) {
        assertThat(raw).contains(part);
      }
    };
  }

  @Test
  void 김해_출발을_변환한다() {
    server.expect(requestTo(startsWith(INFO)))
        .andExpect(rawQueryContains("schAirCode=PUS", "schIOType=O"))
        .andRespond(withSuccess(page(info("KE1505", "0630", "0638", "O", "CJU", "부산/김해", "제주")), MediaType.APPLICATION_JSON));
    server.expect(requestTo(startsWith(DEPART)))
        .andExpect(rawQueryContains("searchday=20261201", "airport_code=PUS"))
        .andRespond(withSuccess(page(), MediaType.APPLICATION_JSON));

    FlightFetchResult result = kacFlightService.getFlights(Airport.PUS, FlightType.DEPARTURE, DATE);

    assertThat(result.partial()).isFalse();
    assertThat(result.flights()).hasSize(1);
    Flight flight = result.flights().get(0);
    assertThat(flight.flightNumber()).isEqualTo("KE1505");
    assertThat(flight.airline()).isEqualTo("대한항공");
    assertThat(flight.scheduledAt()).isEqualTo(LocalDateTime.of(2026, 12, 1, 6, 30));
    assertThat(flight.estimatedAt()).isEqualTo(LocalDateTime.of(2026, 12, 1, 6, 38));
    assertThat(flight.line()).isEqualTo(LineType.DOMESTIC);
    assertThat(flight.originCode()).isEqualTo("PUS");
    assertThat(flight.originName()).isEqualTo("부산/김해");
    assertThat(flight.destinationCode()).isEqualTo("CJU");
    assertThat(flight.destinationName()).isEqualTo("제주");
    assertThat(flight.gate()).isEqualTo("31");
    assertThat(flight.statusLabel()).isEqualTo("출발");
    assertThat(flight.terminal()).isNull();
    server.verify();
  }

  @Test
  void 도착은_출발지와_도착지가_반대다() {
    server.expect(requestTo(startsWith(INFO)))
        .andExpect(rawQueryContains("schIOType=I"))
        .andRespond(withSuccess(page(info("LJ668", "0605", "0618", "I", "CEB", "세부", "부산/김해")), MediaType.APPLICATION_JSON));
    server.expect(requestTo(startsWith(ARRIVAL)))
        .andRespond(withSuccess(page(), MediaType.APPLICATION_JSON));

    Flight flight = kacFlightService.getFlights(Airport.PUS, FlightType.ARRIVAL, DATE).flights().get(0);

    assertThat(flight.originCode()).isEqualTo("CEB");
    assertThat(flight.originName()).isEqualTo("세부");
    assertThat(flight.destinationCode()).isEqualTo("PUS");
    assertThat(flight.destinationName()).isEqualTo("부산/김해");
  }

  @Test
  void 자정을_넘긴_지연은_다음날이다() {
    server.expect(requestTo(startsWith(INFO)))
        .andRespond(withSuccess(page(info("KE1599", "2350", "0020", "O", "GMP", "부산/김해", "서울/김포")), MediaType.APPLICATION_JSON));
    server.expect(requestTo(startsWith(DEPART))).andRespond(withSuccess(page(), MediaType.APPLICATION_JSON));

    Flight flight = kacFlightService.getFlights(Airport.PUS, FlightType.DEPARTURE, DATE).flights().get(0);

    assertThat(flight.scheduledAt()).isEqualTo(LocalDateTime.of(2026, 12, 1, 23, 50));
    assertThat(flight.estimatedAt()).isEqualTo(LocalDateTime.of(2026, 12, 2, 0, 20));
  }

  @Test
  void 자정_직후_예정편이_전날_밤에_도착하면_변경시각은_전날이다() {
    server.expect(requestTo(startsWith(INFO)))
        .andRespond(withSuccess(page(info("LJ202", "0005", "2355", "I", "GMP", "서울/김포", "부산/김해")), MediaType.APPLICATION_JSON));
    server.expect(requestTo(startsWith(ARRIVAL))).andRespond(withSuccess(page(), MediaType.APPLICATION_JSON));

    Flight flight = kacFlightService.getFlights(Airport.PUS, FlightType.ARRIVAL, DATE).flights().get(0);

    assertThat(flight.scheduledAt()).isEqualTo(LocalDateTime.of(2026, 12, 1, 0, 5));
    assertThat(flight.estimatedAt()).isEqualTo(LocalDateTime.of(2026, 11, 30, 23, 55));
  }

  @Test
  void 변경시각이_비면_null이다() {
    server.expect(requestTo(startsWith(INFO)))
        .andRespond(withSuccess(page(info("KE1505", "0630", "", "O", "CJU", "부산/김해", "제주")), MediaType.APPLICATION_JSON));
    server.expect(requestTo(startsWith(DEPART))).andRespond(withSuccess(page(), MediaType.APPLICATION_JSON));

    Flight flight = kacFlightService.getFlights(Airport.PUS, FlightType.DEPARTURE, DATE).flights().get(0);

    assertThat(flight.estimatedAt()).isNull();
  }

  @Test
  void 코드쉐어를_묶는다() {
    server.expect(requestTo(startsWith(INFO)))
        .andRespond(withSuccess(page(
            info("BX8685", "0700", "0705", "O", "GMP", "부산/김해", "서울/김포"),
            info("LJ3743", "0700", "0705", "O", "GMP", "부산/김해", "서울/김포"),
            info("OZ8105", "0700", "0705", "O", "GMP", "부산/김해", "서울/김포")), MediaType.APPLICATION_JSON));
    server.expect(requestTo(startsWith(DEPART)))
        .andExpect(rawQueryContains("searchday=20261201", "airport_code=PUS"))
        .andRespond(withSuccess(page(
            "{\"flightid\":\"BX8685\",\"codeshare\":\"Y\",\"masterflightid\":\"BX8685\",\"scheduledatetime\":\"202612010700\"}",
            "{\"flightid\":\"LJ3743\",\"codeshare\":\"Y\",\"masterflightid\":\"BX8685\",\"scheduledatetime\":\"202612010700\"}",
            "{\"flightid\":\"OZ8105\",\"codeshare\":\"Y\",\"masterflightid\":\"BX8685\",\"scheduledatetime\":\"202612010700\"}"),
            MediaType.APPLICATION_JSON));

    FlightFetchResult result = kacFlightService.getFlights(Airport.PUS, FlightType.DEPARTURE, DATE);

    assertThat(result.flights()).extracting(Flight::flightNumber).containsExactly("BX8685");
    assertThat(result.flights().get(0).codeshareFlightNumbers()).containsExactly("LJ3743", "OZ8105");
    assertThat(result.partial()).isFalse();
  }

  @Test
  void 같은_편이_두_번_오면_하나만_남긴다() {
    server.expect(requestTo(startsWith(INFO)))
        .andRespond(withSuccess(page(
            info("BX571", "1050", "1056", "O", "TPE", "부산/김해", "타이페이/타오위안"),
            info("BX571", "1050", "1056", "O", "TPE", "부산/김해", "타이페이/타오위안")), MediaType.APPLICATION_JSON));
    server.expect(requestTo(startsWith(DEPART))).andRespond(withSuccess(page(), MediaType.APPLICATION_JSON));

    FlightFetchResult result = kacFlightService.getFlights(Airport.PUS, FlightType.DEPARTURE, DATE);

    assertThat(result.flights()).extracting(Flight::flightNumber).containsExactly("BX571");
  }

  @Test
  void 코드쉐어_대응표가_실패하면_묶지_않고_partial() {
    server.expect(requestTo(startsWith(INFO)))
        .andRespond(withSuccess(page(
            info("BX8685", "0700", "0705", "O", "GMP", "부산/김해", "서울/김포"),
            info("LJ3743", "0700", "0705", "O", "GMP", "부산/김해", "서울/김포"),
            info("OZ8105", "0700", "0705", "O", "GMP", "부산/김해", "서울/김포")), MediaType.APPLICATION_JSON));
    server.expect(requestTo(startsWith(DEPART)))
        .andRespond(withStatus(HttpStatus.FORBIDDEN).contentType(MediaType.APPLICATION_JSON)
            .body("{\"OpenAPI_ServiceResponse\":{\"cmmMsgHeader\":{\"errMsg\":\"SERVICE_KEY_IS_NOT_REGISTERED_ERROR\"}}}"));

    FlightFetchResult result = kacFlightService.getFlights(Airport.PUS, FlightType.DEPARTURE, DATE);

    assertThat(result.flights()).hasSize(3);
    assertThat(result.partial()).isTrue();
  }
}
