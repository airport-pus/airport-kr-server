package com.airportkr.common.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.tags.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class SwaggerConfigTest {

  private final SwaggerConfig swaggerConfig = new SwaggerConfig();

  private static Operation operation() {
    return new Operation().responses(new ApiResponses().addApiResponse("200", new ApiResponse().description("OK")));
  }

  private static OpenAPI openApi(Operation flights, Operation groups) {
    return new OpenAPI()
        .paths(new Paths()
            .addPathItem("/api/airports/{airport}/flights", new PathItem().get(flights))
            .addPathItem("/api/airports/{airport}/parking-fee/groups", new PathItem().get(groups)))
        .tags(new ArrayList<>(List.of(
            new Tag().name("Parking Fee API"), new Tag().name("Parking Lot API"),
            new Tag().name("Congestion API"), new Tag().name("Flight API"))));
  }

  @Test
  void API별_오류_응답을_상태별로_붙인다() {
    Operation flights = operation();
    Operation groups = operation();
    OpenAPI openApi = openApi(flights, groups);

    swaggerConfig.errorResponseCustomizer().customise(openApi);

    assertThat(flights.getResponses()).containsOnlyKeys("200", "400", "404", "500", "502", "504");
    assertThat(flights.getResponses().get("400").getDescription()).isEqualTo("TYPE_MISMATCH, NULL_VALUE");
    assertThat(flights.getResponses().get("400").getContent().get("application/json").getExamples())
        .containsOnlyKeys("TYPE_MISMATCH", "NULL_VALUE");
    assertThat(flights.getResponses().get("504").getContent().get("application/json").getExamples()
        .get("EXTERNAL_API_TIMEOUT").getValue())
        .isEqualTo(Map.of("status", 504, "errorCode", "EXTERNAL_API_TIMEOUT",
            "message", "외부 데이터 제공처의 응답이 늦습니다.", "timestamp", "2026-12-01T10:00:00"));
    assertThat(groups.getResponses()).containsOnlyKeys("200", "404", "500");
    assertThat(openApi.getComponents().getSchemas()).containsKey("ErrorResponse");
  }

  @Test
  void API_순서는_항공편_혼잡도_주차장_현황_주차요금() {
    OpenAPI openApi = openApi(operation(), operation());

    swaggerConfig.errorResponseCustomizer().customise(openApi);

    assertThat(openApi.getTags()).extracting(Tag::getName)
        .containsExactly("Flight API", "Congestion API", "Parking Lot API", "Parking Fee API");
  }

  @Test
  void 문서_상단_오류_표에_모든_오류_코드가_있다() {
    String description = SwaggerConfig.description();

    for (SwaggerConfig.ApiError error : SwaggerConfig.ApiError.values()) {
      assertThat(description).contains("| " + error.getStatus() + " | " + error.name() + " | ");
    }
  }
}
