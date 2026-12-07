package com.airportkr.common.config;

import com.airportkr.common.exception.ErrorResponse;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.examples.Example;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import lombok.Getter;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Configuration
public class SwaggerConfig {

  private static final String ERROR_SCHEMA = "ErrorResponse";
  private static final String EXAMPLE_TIMESTAMP = "2026-12-01T10:00:00";

  // Swagger UI 의 API 순서
  private static final List<String> TAG_ORDER = List.of("Flight API", "Congestion API", "Parking Lot API", "Parking Fee API");

  // API별로 생길 수 있는 오류 (모든 API에 500 SERVER_UNKNOWN 을 더한다). 컨트롤러에 어노테이션을 늘리지 않으려고 여기서 붙인다.
  private static final Map<String, List<ApiError>> ERRORS_BY_OPERATION = Map.of(
      "GET /api/airports/{airport}/flights", List.of(
          ApiError.TYPE_MISMATCH, ApiError.NULL_VALUE, ApiError.AIRPORT_NOT_FOUND,
          ApiError.EXTERNAL_API_ERROR, ApiError.EXTERNAL_API_TIMEOUT),
      "GET /api/airports/{airport}/congestion", List.of(
          ApiError.AIRPORT_NOT_FOUND, ApiError.EXTERNAL_API_ERROR, ApiError.EXTERNAL_API_TIMEOUT),
      "GET /api/airports/{airport}/parking-lots", List.of(
          ApiError.AIRPORT_NOT_FOUND, ApiError.EXTERNAL_API_ERROR, ApiError.EXTERNAL_API_TIMEOUT),
      "POST /api/airports/{airport}/parking-fee", List.of(
          ApiError.INVALID_ARGUMENT, ApiError.VEHICLE_TYPE_NOT_SUPPORTED, ApiError.AIRPORT_NOT_FOUND,
          ApiError.FEE_GROUP_NOT_FOUND),
      "GET /api/airports/{airport}/parking-fee/groups", List.of(ApiError.AIRPORT_NOT_FOUND)
  );

  // 오류 코드 (GlobalExceptionHandler, 기능별 예외와 같은 값). 문서 상단 표와 API별 오류 응답을 여기서 만든다.
  @Getter
  enum ApiError {
    INVALID_ARGUMENT(400, "잘못된 값이 들어왔습니다.", "잘못된 값이 들어왔습니다. (주차 기간 오류는 \"주차 기간이 올바르지 않습니다.\")"),
    TYPE_MISMATCH(400, "파라미터 타입이 일치하지 않습니다."),
    NULL_VALUE(400, "필수 값이 누락되었습니다."),
    VEHICLE_TYPE_NOT_SUPPORTED(400, "이 주차장은 해당 차종 요금이 없습니다."),
    AIRPORT_NOT_FOUND(404, "지원하지 않는 공항입니다."),
    FEE_GROUP_NOT_FOUND(404, "요금표를 찾을 수 없습니다."),
    NOT_FOUND(404, "요청한 경로를 찾을 수 없습니다."),
    METHOD_NOT_ALLOWED(405, "지원하지 않는 요청 방식입니다."),
    SERVER_UNKNOWN(500, "서버에서 알 수 없는 에러가 발생했습니다."),
    EXTERNAL_API_ERROR(502, "외부 데이터 제공처에서 오류가 발생했습니다."),
    EXTERNAL_API_TIMEOUT(504, "외부 데이터 제공처의 응답이 늦습니다.");

    private final int status;
    private final String message;
    private final String tableDescription;

    ApiError(int status, String message) {
      this(status, message, message);
    }

    ApiError(int status, String message, String tableDescription) {
      this.status = status;
      this.message = message;
      this.tableDescription = tableDescription;
    }
  }

  @Bean
  public OpenAPI openAPI() {
    return new OpenAPI()
        .info(new Info().title("Airport-kr API 문서").version("v1").description(description()))
        .addServersItem(new Server().url("/").description("API Server"));
  }

  @Bean
  public OpenApiCustomizer errorResponseCustomizer() {
    return openApi -> {
      if (openApi.getComponents() == null) {
        openApi.setComponents(new Components());
      }
      ModelConverters.getInstance().read(ErrorResponse.class).forEach(openApi.getComponents()::addSchemas);

      if (openApi.getPaths() != null) {
        openApi.getPaths().forEach((path, item) -> item.readOperationsMap().forEach(
            (method, operation) -> addErrorResponses(operation, ERRORS_BY_OPERATION.getOrDefault(method + " " + path, List.of()))));
      }

      if (openApi.getTags() != null) {
        openApi.getTags().sort(Comparator.comparingInt(SwaggerConfig::tagOrder));
      }
    };
  }

  static void addErrorResponses(Operation operation, List<ApiError> errors) {
    Map<Integer, List<ApiError>> byStatus = new TreeMap<>();
    errors.forEach(error -> byStatus.computeIfAbsent(error.getStatus(), status -> new ArrayList<>()).add(error));
    byStatus.computeIfAbsent(ApiError.SERVER_UNKNOWN.getStatus(), status -> new ArrayList<>()).add(ApiError.SERVER_UNKNOWN);

    byStatus.forEach((status, statusErrors) -> {
      Map<String, Example> examples = new LinkedHashMap<>();
      statusErrors.forEach(error -> examples.put(error.name(), new Example().value(Map.of(
          "status", error.getStatus(),
          "errorCode", error.name(),
          "message", error.getMessage(),
          "timestamp", EXAMPLE_TIMESTAMP))));

      MediaType mediaType = new MediaType()
          .schema(new Schema<>().$ref("#/components/schemas/" + ERROR_SCHEMA))
          .examples(examples);
      String description = statusErrors.stream().map(ApiError::name).collect(Collectors.joining(", "));
      operation.getResponses().addApiResponse(String.valueOf(status),
          new ApiResponse().description(description).content(new Content().addMediaType("application/json", mediaType)));
    });
  }

  private static int tagOrder(Tag tag) {
    int index = TAG_ORDER.indexOf(tag.getName());
    return index < 0 ? TAG_ORDER.size() : index;
  }

  static String description() {
    String table = Arrays.stream(ApiError.values())
        .map(error -> "| " + error.getStatus() + " | " + error.name() + " | " + error.getTableDescription() + " |")
        .collect(Collectors.joining("\n"));
    return """
        김해·김포·제주·인천 공항의 항공편, 출국장 혼잡도, 주차장 현황, 주차요금 계산 API입니다.

        ### 공통 규칙
        - 공항 코드: `GMP` 김포, `PUS` 김해, `CJU` 제주, `ICN` 인천 (대소문자 무관)
        - 시각: 한국 시간, 시간대 표기 없음 (예: `2026-12-07T21:08:09`)
        - 항공편·출국장 혼잡도·주차장 현황은 1분 동안 캐시합니다. 외부 API가 실패하면 30초 동안은 다시 부르지 않고 바로 오류로 응답합니다.
        - `partial`: 데이터 출처 일부가 실패해 남은 결과만 담았을 때 `true`
        ### 상태 코드 및 오류 메시지 형식:
        | 상태 코드 | 오류 코드 | 설명 |
        | --- | --- | --- |
        %s
        ### 오류 메시지 예시:
        ```json
        {
          "status": 404,
          "errorCode": "AIRPORT_NOT_FOUND",
          "message": "지원하지 않는 공항입니다.",
          "timestamp": "%s"
        }
        ```""".formatted(table, EXAMPLE_TIMESTAMP);
  }
}
