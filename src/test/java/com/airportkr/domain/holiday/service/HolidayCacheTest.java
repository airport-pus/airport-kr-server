package com.airportkr.domain.holiday.service;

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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

// @Cacheable 이 프록시를 통해 실제로 적용되는지 확인한다 (같은 연도는 한 번만, 다른 연도는 따로)
@SpringJUnitConfig(HolidayCacheTest.TestConfig.class)
class HolidayCacheTest {

  private static final String BASE = "https://apis.data.go.kr";
  private static final String HOLIDAY = BASE + "/B090041/openapi/service/SpcdeInfoService/getRestDeInfo?";
  private static final String PAGE = """
      {"response":{"header":{"resultCode":"00","resultMsg":"NORMAL SERVICE."},
       "body":{"items":{"item":[{"isHoliday":"Y","locdate":20261225}]},"totalCount":1}}}
      """;

  @Configuration
  @Import({CacheConfig.class, HolidayService.class})
  static class TestConfig {

    private final RestClient.Builder builder = RestClient.builder();

    @Bean
    MockRestServiceServer mockRestServiceServer() {
      return MockRestServiceServer.bindTo(builder).build();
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
  private HolidayService holidayService;

  @Test
  void 같은_연도는_한_번만_부른다() {
    server.expect(ExpectedCount.once(), requestTo(startsWith(HOLIDAY)))
        .andExpect(request -> assertThat(request.getURI().getRawQuery()).contains("solYear=2026"))
        .andRespond(withSuccess(PAGE, MediaType.APPLICATION_JSON));
    server.expect(ExpectedCount.once(), requestTo(startsWith(HOLIDAY)))
        .andExpect(request -> assertThat(request.getURI().getRawQuery()).contains("solYear=2027"))
        .andRespond(withSuccess(PAGE, MediaType.APPLICATION_JSON));

    holidayService.getHolidays(2026);
    holidayService.getHolidays(2026);
    holidayService.getHolidays(2027);

    server.verify();
  }
}
