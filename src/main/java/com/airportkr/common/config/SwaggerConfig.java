package com.airportkr.common.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(
    info = @Info(
        title = "Airport-kr API 문서",
        description = ("""
            ### 상태 코드 및 오류 메시지 형식:
            | 상태 코드 | 오류 코드 | 설명 |
            | --- | --- | --- |
            | 400 | INVALID_ARGUMENT | 잘못된 값이 들어왔습니다. |
            | 400 | TYPE_MISMATCH | 파라미터 타입이 일치하지 않습니다. |
            | 400 | NULL_VALUE | 필수 값이 누락되었습니다. |
            | 400 | VEHICLE_TYPE_NOT_SUPPORTED | 이 주차장은 해당 차종 요금이 없습니다. |
            | 404 | AIRPORT_NOT_FOUND | 지원하지 않는 공항입니다. |
            | 404 | FEE_GROUP_NOT_FOUND | 요금표를 찾을 수 없습니다. |
            | 404 | NOT_FOUND | 요청한 경로를 찾을 수 없습니다. |
            | 405 | METHOD_NOT_ALLOWED | 지원하지 않는 요청 방식입니다. |
            | 500 | SERVER_UNKNOWN | 서버에서 알 수 없는 에러가 발생했습니다. |
            | 502 | EXTERNAL_API_ERROR | 외부 데이터 제공처에서 오류가 발생했습니다. |
            | 504 | EXTERNAL_API_TIMEOUT | 외부 데이터 제공처의 응답이 늦습니다. |
            ### 오류 메시지 예시:
            ```json
            {
              "status": 404,
              "errorCode": "AIRPORT_NOT_FOUND",
              "message": "지원하지 않는 공항입니다.",
              "timestamp": "2026-12-01T10:00:00"
            }
            ```""")
    )
)
public class SwaggerConfig {

  @Bean
  public OpenAPI openAPI() {
    return new OpenAPI()
        .addServersItem(new Server().url("/").description("API Server"));
  }
}
