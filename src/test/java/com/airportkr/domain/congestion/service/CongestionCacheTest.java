package com.airportkr.domain.congestion.service;

import com.airportkr.common.client.DataGoKrClient;
import com.airportkr.common.config.ApiProperties;
import com.airportkr.common.config.CacheConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

// @Cacheable 이 프록시를 통해 실제로 적용되는지 확인한다 (한국공항공사는 공항이 달라도 한 번만, 인천도 한 번만)
@SpringJUnitConfig(CongestionCacheTest.TestConfig.class)
class CongestionCacheTest {

  private static final String BASE = "https://apis.data.go.kr";
  private static final String EMPTY_PAGE = """
      {"response":{"header":{"resultCode":"00","resultMsg":"NORMAL SERVICE."},"body":{"items":"","totalCount":0}}}
      """;

  @Configuration
  @Import({CacheConfig.class, CongestionService.class, KacCongestionService.class, IiacCongestionService.class})
  static class TestConfig {

    private final RestClient.Builder builder = RestClient.builder();

    @Bean
    MockRestServiceServer mockRestServiceServer() {
      return MockRestServiceServer.bindTo(builder).ignoreExpectOrder(true).build();
    }

    @Bean
    DataGoKrClient dataGoKrClient(MockRestServiceServer mockRestServiceServer) {
      ApiProperties apiProperties = new ApiProperties();
      apiProperties.setBaseUrl(BASE);
      apiProperties.setServiceKey("test-key");
      apiProperties.setConnectTimeout(Duration.ofSeconds(3));
      apiProperties.setReadTimeout(Duration.ofSeconds(10));
      return new DataGoKrClient(builder.build(), apiProperties, JsonMapper.builder().build());
    }
  }

  @Autowired
  private MockRestServiceServer server;

  @Autowired
  private CongestionService congestionService;

  @Test
  void 같은_출처는_한_번만_부른다() {
    server.expect(ExpectedCount.once(), requestTo(startsWith(BASE + "/B551178/airport-congestion/v1?")))
        .andRespond(withSuccess(EMPTY_PAGE, MediaType.APPLICATION_JSON));
    server.expect(ExpectedCount.once(), requestTo(startsWith(BASE + "/B551177/statusOfDepartureCongestion/")))
        .andRespond(withSuccess(EMPTY_PAGE, MediaType.APPLICATION_JSON));
    server.expect(ExpectedCount.once(), requestTo(startsWith(BASE + "/B551177/statusOfDepartureCongestionT2/")))
        .andRespond(withSuccess(EMPTY_PAGE, MediaType.APPLICATION_JSON));

    congestionService.getCongestion("PUS");
    congestionService.getCongestion("GMP");
    congestionService.getCongestion("CJU");
    congestionService.getCongestion("ICN");
    congestionService.getCongestion("ICN");

    server.verify();
  }
}
