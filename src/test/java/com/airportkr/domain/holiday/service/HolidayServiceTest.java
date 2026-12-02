package com.airportkr.domain.holiday.service;

import com.airportkr.common.client.DataGoKrClient;
import com.airportkr.common.config.ApiProperties;
import com.airportkr.common.exception.ExternalApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.response.DefaultResponseCreator;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.LocalDate;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class HolidayServiceTest {

  private static final String BASE = "https://apis.data.go.kr";
  private static final String HOLIDAY = BASE + "/B090041/openapi/service/SpcdeInfoService/getRestDeInfo?";

  private MockRestServiceServer server;
  private HolidayService holidayService;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder();
    server = MockRestServiceServer.bindTo(builder).build();

    ApiProperties apiProperties = new ApiProperties();
    apiProperties.setBaseUrl(BASE);
    apiProperties.setServiceKey("test-key");
    apiProperties.setConnectTimeout(Duration.ofSeconds(3));
    apiProperties.setReadTimeout(Duration.ofSeconds(10));

    holidayService = new HolidayService(new DataGoKrClient(builder.build(), apiProperties, JsonMapper.builder().build()));
  }

  private static String page(String... items) {
    return """
        {"response":{"header":{"resultCode":"00","resultMsg":"NORMAL SERVICE."},
         "body":{"items":{"item":[%s]},"totalCount":%d,"pageNo":1,"numOfRows":100}}}
        """.formatted(String.join(",", items), items.length);
  }

  @Test
  void 해당_연도_공휴일을_읽는다() {
    server.expect(requestTo(startsWith(HOLIDAY)))
        .andExpect(request -> {
          String raw = request.getURI().getRawQuery();
          assertThat(raw).contains("solYear=2026", "_type=json");
          assertThat(raw).doesNotContain("&type=json");
        })
        .andRespond(withSuccess(page(
            "{\"dateKind\":\"01\",\"dateName\":\"전국동시지방선거\",\"isHoliday\":\"Y\",\"locdate\":20260603,\"seq\":1}",
            "{\"dateKind\":\"01\",\"dateName\":\"기독탄신일\",\"isHoliday\":\"Y\",\"locdate\":20261225,\"seq\":1}"),
            MediaType.APPLICATION_JSON));

    assertThat(holidayService.getHolidays(2026))
        .containsExactlyInAnyOrder(LocalDate.of(2026, 6, 3), LocalDate.of(2026, 12, 25));
    server.verify();
  }

  @Test
  void isHoliday가_N이면_뺀다() {
    server.expect(requestTo(startsWith(HOLIDAY)))
        .andRespond(withSuccess(page(
            "{\"dateName\":\"어버이날\",\"isHoliday\":\"N\",\"locdate\":20260508}",
            "{\"dateName\":\"어린이날\",\"isHoliday\":\"Y\",\"locdate\":20260505}"),
            MediaType.APPLICATION_JSON));

    assertThat(holidayService.getHolidays(2026)).containsExactly(LocalDate.of(2026, 5, 5));
  }

  @Test
  void 응답_형식이_이상하면_외부_API_오류() {
    server.expect(requestTo(startsWith(HOLIDAY)))
        .andRespond(withSuccess(page("{\"dateName\":\"이상한날\",\"isHoliday\":\"Y\",\"locdate\":\"abc\"}"),
            MediaType.APPLICATION_JSON));

    assertThatThrownBy(() -> holidayService.getHolidays(2026)).isInstanceOf(ExternalApiException.class);
  }

  @Test
  void 실패하면_잠시_다시_부르지_않는다() {
    server.expect(ExpectedCount.once(), requestTo(startsWith(HOLIDAY))).andRespond(forbidden());

    assertThatThrownBy(() -> holidayService.getHolidays(2026)).isInstanceOf(ExternalApiException.class);
    assertThatThrownBy(() -> holidayService.getHolidays(2026)).isInstanceOf(ExternalApiException.class);
    server.verify();
  }

  @Test
  void 실패해도_전에_받은_값이_있으면_그_값을_쓴다() {
    server.expect(requestTo(startsWith(HOLIDAY)))
        .andRespond(withSuccess(page("{\"dateName\":\"기독탄신일\",\"isHoliday\":\"Y\",\"locdate\":20261225}"),
            MediaType.APPLICATION_JSON));
    server.expect(requestTo(startsWith(HOLIDAY))).andRespond(forbidden());

    Set<LocalDate> first = holidayService.getHolidays(2026);
    Set<LocalDate> second = holidayService.getHolidays(2026);
    Set<LocalDate> third = holidayService.getHolidays(2026);

    assertThat(second).isEqualTo(first).containsExactly(LocalDate.of(2026, 12, 25));
    assertThat(third).isEqualTo(first);
    server.verify();
  }

  private static DefaultResponseCreator forbidden() {
    return withStatus(HttpStatus.FORBIDDEN).contentType(MediaType.APPLICATION_JSON)
        .body("{\"OpenAPI_ServiceResponse\":{\"cmmMsgHeader\":{\"errMsg\":\"SERVICE_KEY_IS_NOT_REGISTERED_ERROR\"}}}");
  }

  @Test
  void 실패하면_예외() {
    server.expect(requestTo(startsWith(HOLIDAY)))
        .andRespond(withStatus(HttpStatus.FORBIDDEN).contentType(MediaType.APPLICATION_JSON)
            .body("{\"OpenAPI_ServiceResponse\":{\"cmmMsgHeader\":{\"errMsg\":\"SERVICE_KEY_IS_NOT_REGISTERED_ERROR\"}}}"));

    assertThatThrownBy(() -> holidayService.getHolidays(2026)).isInstanceOf(ExternalApiException.class);
  }
}
