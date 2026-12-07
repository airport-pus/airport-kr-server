package com.airportkr.domain.congestion.service;

import com.airportkr.common.client.DataGoKrClient;
import com.airportkr.common.config.ApiProperties;
import com.airportkr.domain.airport.domain.Airport;
import com.airportkr.domain.congestion.presentation.dto.CongestionResponse;
import com.airportkr.domain.congestion.service.dto.KacCongestionInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class KacCongestionServiceTest {

  private static final String BASE = "https://apis.data.go.kr";
  private static final String CONGESTION = BASE + "/B551178/airport-congestion/v1?";
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 7, 20, 59);

  // 2026-12-07 20:59 실제 응답 (레벨이 실수로 온다)
  private static final String PAGE = """
      {"response":{"header":{"resultCode":"00","resultMsg":"NORMAL SERVICE."},"body":{"numOfRows":100,"pageNo":1,"totalCount":3,
       "items":{"item":[
        {"IATA_APCD":"GMP","PRC_HR":"20:55","CGDR_A_LVL":1.0,"CGDR_B_LVL":2.0,"CGDR_C_LVL":1.0,"CGDR_ALL_LVL":1.0},
        {"IATA_APCD":"TAE","PRC_HR":"20:55","CGDR_A_LVL":1.0,"CGDR_B_LVL":0.0,"CGDR_C_LVL":1.0,"CGDR_ALL_LVL":1.0},
        {"IATA_APCD":"CJU","PRC_HR":"20:55","CGDR_A_LVL":1.0,"CGDR_B_LVL":1.0,"CGDR_C_LVL":3.0,"CGDR_ALL_LVL":2.0}]}}}}
      """;

  private MockRestServiceServer server;
  private KacCongestionService kacCongestionService;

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
    kacCongestionService = new KacCongestionService(dataGoKrClient);
  }

  private List<KacCongestionInfo> fetch() {
    server.expect(requestTo(startsWith(CONGESTION))).andRespond(withSuccess(PAGE, MediaType.APPLICATION_JSON));
    return kacCongestionService.getAllAirports();
  }

  @Test
  void 한_번_호출로_여러_공항을_받는다() {
    assertThat(fetch()).extracting(KacCongestionInfo::airportCode).containsExactly("GMP", "TAE", "CJU");
    server.verify();
  }

  @Test
  void 공항_행을_국내선_출국장_1곳과_수속_단계_3개로_바꾼다() {
    CongestionResponse response = KacCongestionService.toResponse(Airport.CJU, fetch(), NOW);

    assertThat(response.airport()).isEqualTo("CJU");
    assertThat(response.updatedAt()).isEqualTo(LocalDateTime.of(2026, 12, 7, 20, 55));
    assertThat(response.partial()).isFalse();
    assertThat(response.overall()).isEqualTo(new CongestionResponse.Overall(2, "보통", null));
    assertThat(response.terminals()).isEmpty();
    assertThat(response.departureHalls()).containsExactly(new CongestionResponse.DepartureHall(
        "CJU-DOMESTIC", "국내선 출국장", null, 2, "보통", null, null, null, List.of(
            new CongestionResponse.Stage("SECTION_1", "체크인 → 신분확인", 1, "원활"),
            new CongestionResponse.Stage("SECTION_2", "신분확인 → 보안검색", 1, "원활"),
            new CongestionResponse.Stage("SECTION_3", "보안검색 → 탑승", 3, "혼잡"))));
  }

  @Test
  void 공항_행이_없으면_데이터_없음() {
    CongestionResponse response = KacCongestionService.toResponse(Airport.PUS, fetch(), NOW);

    assertThat(response.overall()).isEqualTo(new CongestionResponse.Overall(0, "미운영", null));
    assertThat(response.terminals()).isEmpty();
    assertThat(response.departureHalls()).isEmpty();
    assertThat(response.updatedAt()).isNull();
  }

  @Test
  void 처리_시각이_지금보다_늦으면_전날() {
    LocalDateTime justAfterMidnight = LocalDateTime.of(2026, 12, 8, 0, 2);

    assertThat(KacCongestionService.parseProcessedAt("23:58", justAfterMidnight))
        .isEqualTo(LocalDateTime.of(2026, 12, 7, 23, 58));
    assertThat(KacCongestionService.parseProcessedAt("00:05", justAfterMidnight))
        .isEqualTo(LocalDateTime.of(2026, 12, 8, 0, 5));
    assertThat(KacCongestionService.parseProcessedAt("", justAfterMidnight)).isNull();
    assertThat(KacCongestionService.parseProcessedAt("25:00", justAfterMidnight)).isNull();
  }
}
