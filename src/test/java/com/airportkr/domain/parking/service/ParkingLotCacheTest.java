package com.airportkr.domain.parking.service;

import com.airportkr.common.client.DataGoKrClient;
import com.airportkr.common.config.ApiProperties;
import com.airportkr.common.config.CacheConfig;
import com.airportkr.domain.airport.domain.Airport;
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

// @Cacheable 이 프록시를 통해 실제로 적용되는지 확인한다 (같은 공항은 한 번만, 공항마다 따로, 인천도 같은 캐시)
@SpringJUnitConfig(ParkingLotCacheTest.TestConfig.class)
class ParkingLotCacheTest {

  private static final String BASE = "https://apis.data.go.kr";
  private static final String KAC = BASE + "/B551178/parking-congestion/info?";
  private static final String IIAC = BASE + "/B551177/StatusOfParking/getTrackingParking?";
  private static final String EMPTY_PAGE = """
      {"response":{"header":{"resultCode":"00","resultMsg":"NORMAL SERVICE."},"body":{"items":"","totalCount":0}}}
      """;

  @Configuration
  @Import({CacheConfig.class, KacParkingLotService.class, IiacParkingLotService.class})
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
  private KacParkingLotService kacParkingLotService;

  @Autowired
  private IiacParkingLotService iiacParkingLotService;

  @Test
  void 같은_공항은_한_번만_부른다() {
    server.expect(ExpectedCount.once(), requestTo(startsWith(KAC)))
        .andExpect(request -> assertThat(request.getURI().getRawQuery()).contains("schAirportCode=PUS"))
        .andRespond(withSuccess(EMPTY_PAGE, MediaType.APPLICATION_JSON));
    server.expect(ExpectedCount.once(), requestTo(startsWith(KAC)))
        .andExpect(request -> assertThat(request.getURI().getRawQuery()).contains("schAirportCode=GMP"))
        .andRespond(withSuccess(EMPTY_PAGE, MediaType.APPLICATION_JSON));
    server.expect(ExpectedCount.once(), requestTo(startsWith(IIAC)))
        .andRespond(withSuccess(EMPTY_PAGE, MediaType.APPLICATION_JSON));

    kacParkingLotService.getParkingLots(Airport.PUS);
    kacParkingLotService.getParkingLots(Airport.PUS);
    kacParkingLotService.getParkingLots(Airport.GMP);
    iiacParkingLotService.getParkingLots();
    iiacParkingLotService.getParkingLots();

    server.verify();
  }
}
