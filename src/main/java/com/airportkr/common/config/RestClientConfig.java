package com.airportkr.common.config;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;

@Configuration
@RequiredArgsConstructor
public class RestClientConfig {

  private final ApiProperties apiProperties;

  @Bean
  @Qualifier("dataGoKrRestClient")
  public RestClient dataGoKrRestClient(RestClient.Builder builder) {
    HttpClient httpClient = HttpClient.newBuilder()
        .connectTimeout(apiProperties.getConnectTimeout())
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build();

    JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
    requestFactory.setReadTimeout(apiProperties.getReadTimeout());

    return builder.clone()
        .requestFactory(requestFactory)
        .build();
  }
}
