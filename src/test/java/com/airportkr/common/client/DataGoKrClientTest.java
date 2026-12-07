package com.airportkr.common.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.hamcrest.Matchers.startsWith;

import com.airportkr.common.config.ApiProperties;
import com.airportkr.common.exception.ExternalApiException;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.RequestMatcher;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class DataGoKrClientTest {

  private static final String BASE = "https://apis.data.go.kr";
  private static final String KEY = "a+b/c==";

  private MockRestServiceServer server;
  private DataGoKrClient client;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder();
    server = MockRestServiceServer.bindTo(builder).build();
    client = new DataGoKrClient(builder.build(), apiProperties(KEY), JsonMapper.builder().build());
  }

  private static ApiProperties apiProperties(String serviceKey) {
    ApiProperties apiProperties = new ApiProperties();
    apiProperties.setBaseUrl(BASE);
    apiProperties.setServiceKey(serviceKey);
    apiProperties.setConnectTimeout(Duration.ofSeconds(3));
    apiProperties.setReadTimeout(Duration.ofSeconds(10));
    return apiProperties;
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
  void 인증키를_인코딩하고_type_json을_붙인다() {
    server
        .expect(requestTo(startsWith(BASE + "/B551178/parking-congestion/info?")))
        .andExpect(method(HttpMethod.GET))
        .andExpect(rawQueryContains("serviceKey=a%2Bb%2Fc%3D%3D", "type=json", "schAirportCode=GMP"))
        .andRespond(
            withSuccess(
                """
                {"response":{"header":{"resultCode":"00","resultMsg":"NORMAL SERVICE."},
                 "body":{"items":{"item":[{"a":1},{"a":2}]},"totalCount":2,"pageNo":1,"numOfRows":10}}}
                """,
                MediaType.APPLICATION_JSON));

    DataGoKrPage page = client.getPage("/B551178/parking-congestion/info", Map.of("schAirportCode", "GMP"));

    assertThat(page.items()).hasSize(2);
    assertThat(page.totalCount()).isEqualTo(2);
    server.verify();
  }

  @Test
  void 공휴일_API처럼_언더스코어_type을_넘기면_type을_추가하지_않는다() {
    server
        .expect(
            request -> {
              String raw = request.getURI().getRawQuery();
              assertThat(raw).contains("_type=json");
              assertThat(raw).doesNotContain("&type=json");
            })
        .andRespond(
            withSuccess(
                """
                {"response":{"header":{"resultCode":"00","resultMsg":"NORMAL SERVICE."},"body":{"items":{"item":{"locdate":20261225}},"totalCount":1}}}
                """,
                MediaType.APPLICATION_JSON));

    DataGoKrPage page =
        client.getPage("/B090041/openapi/service/SpcdeInfoService/getRestDeInfo", Map.of("_type", "json"));

    assertThat(page.items()).hasSize(1);
    assertThat(page.items().get(0).path("locdate").asInt()).isEqualTo(20261225);
  }

  @Test
  void 인천처럼_items가_바로_배열이고_숫자가_문자열이어도_읽는다() {
    server
        .expect(requestTo(startsWith(BASE)))
        .andRespond(
            withSuccess(
                """
                {"response":{"header":{"resultCode":"00","resultMsg":"NORMAL SERVICE."},
                 "body":{"items":[{"floor":"T1"},{"floor":"T2"},{"floor":"T3"}],"totalCount":"3"}}}
                """,
                MediaType.APPLICATION_JSON));

    DataGoKrPage page = client.getPage("/B551177/StatusOfParking/getTrackingParking", Map.of());

    assertThat(page.items()).extracting(n -> n.path("floor").asString()).containsExactly("T1", "T2", "T3");
    assertThat(page.totalCount()).isEqualTo(3);
  }

  @Test
  void items가_빈_문자열이면_빈_목록이다() {
    server
        .expect(requestTo(startsWith(BASE)))
        .andRespond(
            withSuccess(
                """
                {"response":{"header":{"resultCode":"00","resultMsg":"NORMAL SERVICE."},"body":{"items":"","totalCount":0}}}
                """,
                MediaType.APPLICATION_JSON));

    assertThat(client.getPage("/x", Map.of()).items()).isEmpty();
  }

  @Test
  void 게이트웨이_오류는_ExternalApiException이고_원인을_담는다() {
    server
        .expect(requestTo(startsWith(BASE)))
        .andRespond(
            withStatus(HttpStatus.FORBIDDEN)
                .contentType(MediaType.APPLICATION_JSON)
                .body(
                    """
                    {"OpenAPI_ServiceResponse":{"cmmMsgHeader":{"errMsg":"SERVICE_KEY_IS_NOT_REGISTERED_ERROR","returnAuthMsg":"등록되지 않은 서비스키","returnReasonCode":"30"}}}
                    """));

    assertThatThrownBy(() -> client.getPage("/B551177/statusOfPaxFltDeOdpnT1/getPaxFltDeparturesDeOdpT1", Map.of()))
        .isInstanceOfSatisfying(
            ExternalApiException.class,
            e -> {
              assertThat(e.getErrorCode()).isEqualTo("EXTERNAL_API_ERROR");
              assertThat(e.getDetail()).contains("SERVICE_KEY_IS_NOT_REGISTERED_ERROR");
              assertThat(e.getDetail()).doesNotContain(KEY);
              assertThat(e.getSource()).isEqualTo("/B551177/statusOfPaxFltDeOdpnT1/getPaxFltDeparturesDeOdpT1");
            });
  }

  @Test
  void resultCode가_00이_아니면_오류다() {
    server
        .expect(requestTo(startsWith(BASE)))
        .andRespond(
            withSuccess(
                """
                {"response":{"header":{"resultCode":"03","resultMsg":"NODATA_ERROR"},"body":{}}}
                """,
                MediaType.APPLICATION_JSON));

    assertThatThrownBy(() -> client.getPage("/x", Map.of()))
        .isInstanceOf(ExternalApiException.class)
        .hasFieldOrPropertyWithValue("detail", "HTTP 200 resultCode=03 NODATA_ERROR");
  }

  @Test
  void JSON이_아닌_XML_오류_본문에서_메시지를_꺼낸다() {
    server
        .expect(requestTo(startsWith(BASE)))
        .andRespond(
            withStatus(HttpStatus.INTERNAL_SERVER_ERROR)
                .body("<OpenAPI_ServiceResponse><cmmMsgHeader><errMsg>SERVICE ERROR</errMsg></cmmMsgHeader></OpenAPI_ServiceResponse>"));
    server
        .expect(requestTo(startsWith(BASE)))
        .andRespond(
            withStatus(HttpStatus.INTERNAL_SERVER_ERROR)
                .body("<OpenAPI_ServiceResponse><cmmMsgHeader><errMsg>SERVICE ERROR</errMsg></cmmMsgHeader></OpenAPI_ServiceResponse>"));

    assertThatThrownBy(() -> client.getPage("/x", Map.of()))
        .isInstanceOf(ExternalApiException.class)
        .hasFieldOrPropertyWithValue("detail", "HTTP 500 JSON 아님: SERVICE ERROR");
    server.verify();
  }

  @Test
  void getAllItems는_totalCount까지_100건씩_페이지를_넘긴다() {
    String first = page(100, 150);
    String second = page(50, 150);
    server
        .expect(rawQueryContains("pageNo=1", "numOfRows=100"))
        .andRespond(withSuccess(first, MediaType.APPLICATION_JSON));
    server
        .expect(rawQueryContains("pageNo=2", "numOfRows=100"))
        .andRespond(withSuccess(second, MediaType.APPLICATION_JSON));

    List<JsonNode> all = client.getAllItems("/B551178/flight-status/info", Map.of("schAirCode", "PUS"));

    assertThat(all).hasSize(150);
    server.verify();
  }

  @Test
  void 인증키가_없으면_호출하지_않고_오류다() {
    DataGoKrClient noKey =
        new DataGoKrClient(
            RestClient.builder().build(),
            apiProperties(""),
            JsonMapper.builder().build());

    assertThatThrownBy(() -> noKey.getPage("/x", Map.of())).isInstanceOf(ExternalApiException.class);
  }


  @Test
  void 실패한_요청은_30초_동안_다시_부르지_않고_바로_실패한다() {
    server.expect(ExpectedCount.once(), requestTo(startsWith(BASE)))
        .andRespond(withStatus(HttpStatus.FORBIDDEN).contentType(MediaType.TEXT_PLAIN).body("Forbidden"));

    assertThatThrownBy(() -> client.getPage("/x", Map.of("a", 1, "b", 2))).isInstanceOf(ExternalApiException.class);
    assertThatThrownBy(() -> client.getPage("/x", Map.of("b", 2, "a", 1)))
        .isInstanceOfSatisfying(
            ExternalApiException.class,
            e -> {
              assertThat(e.getErrorCode()).isEqualTo("EXTERNAL_API_ERROR");
              assertThat(e.getDetail()).startsWith("최근 실패 재사용: HTTP 403");
              assertThat(e.getSource()).isEqualTo("/x");
            });
    server.verify();
  }

  @Test
  void 파라미터가_다르면_실패와_상관없이_부른다() {
    server.expect(requestTo(startsWith(BASE)))
        .andRespond(withStatus(HttpStatus.FORBIDDEN).contentType(MediaType.TEXT_PLAIN).body("Forbidden"));
    server.expect(requestTo(startsWith(BASE))).andRespond(withSuccess(page(1, 1), MediaType.APPLICATION_JSON));

    assertThatThrownBy(() -> client.getPage("/x", Map.of("a", 1))).isInstanceOf(ExternalApiException.class);
    assertThat(client.getPage("/x", Map.of("a", 2)).items()).hasSize(1);
    server.verify();
  }

  @Test
  void 시간_초과도_기억해_504로_바로_실패한다() {
    server.expect(ExpectedCount.twice(), requestTo(startsWith(BASE)))
        .andRespond(withException(new SocketTimeoutException("Read timed out")));

    assertThatThrownBy(() -> client.getPage("/x", Map.of()))
        .isInstanceOfSatisfying(ExternalApiException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT));
    assertThatThrownBy(() -> client.getPage("/x", Map.of()))
        .isInstanceOfSatisfying(ExternalApiException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT));
    server.verify();
  }

  private static String page(int size, int total) {
    StringBuilder items = new StringBuilder();
    for (int i = 0; i < size; i++) {
      items.append(i == 0 ? "" : ",").append("{\"i\":").append(i).append('}');
    }
    return """
        {"response":{"header":{"resultCode":"00","resultMsg":"NORMAL SERVICE."},"body":{"items":{"item":[%s]},"totalCount":%d}}}
        """
        .formatted(items, total);
  }
}
