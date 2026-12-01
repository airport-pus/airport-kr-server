package com.airportkr.domain.flight.service;

import com.airportkr.common.client.DataGoKrClient;
import com.airportkr.common.config.ApiProperties;
import com.airportkr.common.config.CacheConfig;
import com.airportkr.domain.airport.domain.Airport;
import com.airportkr.domain.flight.presentation.dto.value.FlightType;
import com.airportkr.domain.flight.service.dto.FlightFetchResult;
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
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

// @Cacheable 이 프록시를 통해 실제로 적용되는지 확인한다 (같은 조회는 외부 API를 한 번만 부른다).
@SpringJUnitConfig(FlightCacheTest.TestConfig.class)
class FlightCacheTest {

  private static final String BASE = "https://apis.data.go.kr";
  private static final String EMPTY_PAGE = """
      {"response":{"header":{"resultCode":"00","resultMsg":"NORMAL SERVICE."},"body":{"items":"","totalCount":0}}}
      """;

  @Configuration
  @Import({CacheConfig.class, KacFlightService.class, KacCodeshareService.class})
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
  private KacFlightService kacFlightService;

  @Test
  void 같은_조회는_외부_API를_한_번만_부른다() {
    server.expect(ExpectedCount.once(), requestTo(startsWith(BASE + "/B551178/flight-status/info?")))
        .andRespond(withSuccess(EMPTY_PAGE, MediaType.APPLICATION_JSON));
    server.expect(ExpectedCount.once(), requestTo(startsWith(BASE + "/B551178/flight-status/depart?")))
        .andRespond(withSuccess(EMPTY_PAGE, MediaType.APPLICATION_JSON));
    LocalDate date = LocalDate.of(2026, 12, 1);

    FlightFetchResult first = kacFlightService.getFlights(Airport.PUS, FlightType.DEPARTURE, date);
    FlightFetchResult second = kacFlightService.getFlights(Airport.PUS, FlightType.DEPARTURE, date);

    assertThat(second).isSameAs(first);
    server.verify();
  }
}
