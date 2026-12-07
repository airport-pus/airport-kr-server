package com.airportkr.domain.congestion.service;

import com.airportkr.domain.airport.domain.Airport;
import com.airportkr.domain.congestion.presentation.dto.CongestionResponse;
import com.airportkr.domain.congestion.service.dto.IiacCongestionInfo;
import com.airportkr.domain.congestion.service.dto.KacCongestionInfo;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;

// 4개 공항이 같은 JSON 형식으로 나가는지 (같은 키, 목록은 항상 배열)
class CongestionResponseFormatTest {

  private final JsonMapper jsonMapper = JsonMapper.builder().build();

  private JsonNode kac(Airport airport) {
    List<KacCongestionInfo> infos = List.of(
        new KacCongestionInfo("GMP", "20:55", 1.0, 2.0, 1.0, 2.0),
        new KacCongestionInfo("PUS", "20:55", 3.0, 3.0, 4.0, 3.0),
        new KacCongestionInfo("CJU", "20:55", 1.0, 1.0, 3.0, 2.0));
    return jsonMapper.valueToTree(KacCongestionService.toResponse(airport, infos, LocalDateTime.of(2026, 12, 7, 21, 0)));
  }

  private JsonNode icn() {
    CongestionResponse response = IiacCongestionService.toResponse(
        List.of(new IiacCongestionInfo("DG3_E", "P01", "22", "103", "20261207205800", "00:00~24:00")),
        List.of(new IiacCongestionInfo("DG1_A", "P03", "6", "43", "20261207205800", "00:00~24:00")),
        LocalTime.of(21, 0));
    return jsonMapper.valueToTree(response);
  }

  private static Set<String> keys(JsonNode node) {
    Set<String> keys = new TreeSet<>();
    node.properties().forEach(entry -> keys.add(entry.getKey()));
    return keys;
  }

  @Test
  void 공항과_상관없이_키가_같다() {
    JsonNode icn = icn();

    for (Airport airport : List.of(Airport.GMP, Airport.PUS, Airport.CJU)) {
      JsonNode kac = kac(airport);
      assertThat(keys(kac)).isEqualTo(keys(icn));
      assertThat(keys(kac.get("overall"))).isEqualTo(keys(icn.get("overall")));
      assertThat(keys(kac.get("departureHalls").get(0))).isEqualTo(keys(icn.get("departureHalls").get(0)));
    }
  }

  @Test
  void 목록은_해당이_없어도_빈_배열() {
    JsonNode icn = icn();
    JsonNode pus = kac(Airport.PUS);

    assertThat(pus.get("terminals").isArray()).isTrue();
    assertThat(pus.get("terminals")).isEmpty();
    assertThat(icn.get("departureHalls").get(0).get("stages").isArray()).isTrue();
    assertThat(icn.get("departureHalls").get(0).get("stages")).isEmpty();
    assertThat(pus.get("departureHalls").get(0).get("stages")).hasSize(3);
  }

  @Test
  void 데이터가_없는_공항도_같은_형식() {
    JsonNode missing = jsonMapper.valueToTree(KacCongestionService.toResponse(Airport.PUS, List.of(), LocalDateTime.of(2026, 12, 7, 21, 0)));

    assertThat(keys(missing)).isEqualTo(keys(icn()));
    assertThat(missing.get("terminals").isArray()).isTrue();
    assertThat(missing.get("departureHalls").isArray()).isTrue();
  }
}
