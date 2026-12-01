package com.airportkr.common.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "spring.api")
public class ApiProperties {

  private String serviceKey;
  private String baseUrl;
  private Duration connectTimeout;
  private Duration readTimeout;
}
