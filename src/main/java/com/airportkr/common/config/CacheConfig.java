package com.airportkr.common.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.Map;

@EnableCaching
@Configuration
public class CacheConfig {

  public static final String FLIGHTS = "flights";
  public static final String KAC_CODESHARE = "kacCodeshare";
  public static final String CONGESTION = "congestion";
  public static final String PARKING_STATUS = "parkingStatus";
  public static final String HOLIDAYS = "holidays";

  // 캐시별 유지 시간 (docs/design.md 6-2)
  private static final Map<String, Duration> CACHE_TTL = Map.of(
      FLIGHTS, Duration.ofSeconds(60),
      KAC_CODESHARE, Duration.ofMinutes(5),
      CONGESTION, Duration.ofSeconds(60),
      PARKING_STATUS, Duration.ofSeconds(60),
      HOLIDAYS, Duration.ofHours(24)
  );

  @Bean
  public CacheManager cacheManager() {
    CaffeineCacheManager cacheManager = new CaffeineCacheManager();
    cacheManager.setAllowNullValues(false);
    CACHE_TTL.forEach((name, ttl) -> cacheManager.registerCustomCache(
        name,
        Caffeine.newBuilder()
            .expireAfterWrite(ttl)
            .maximumSize(1_000)
            .build()
    ));
    return cacheManager;
  }
}
