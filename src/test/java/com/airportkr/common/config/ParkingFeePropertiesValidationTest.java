package com.airportkr.common.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// parking-fees.yml 에 오타·누락이 있으면 서버가 시작되지 않아야 한다 (값이 0으로 들어가 무료로 계산되는 것을 막음)
class ParkingFeePropertiesValidationTest {

  @Configuration
  @EnableConfigurationProperties(ParkingFeeProperties.class)
  static class TestConfig {
  }

  private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(TestConfig.class);

  private static List<String> validGroup(int index, String id) {
    String prefix = "parking-fees.groups[" + index + "].";
    List<String> values = new ArrayList<>(List.of(
        prefix + "id=" + id,
        prefix + "airport=PUS",
        prefix + "name=P1, P2 여객주차장",
        prefix + "day-rule=WEEKDAY_HOLIDAY",
        prefix + "free-minutes=20"));
    for (String field : List.of("base-minutes=30", "base-fee=900", "unit-minutes=10", "unit-fee=300",
        "max-weekday=10000", "max-holiday=15000")) {
      values.add(prefix + "small." + field);
    }
    return values;
  }

  private static List<String> lot(int index, String id, String airport, String terminal, String feeGroupId) {
    String prefix = "parking-fees.lots[" + index + "].";
    List<String> values = new ArrayList<>(List.of(
        prefix + "id=" + id,
        prefix + "airport=" + airport,
        prefix + "name=" + id,
        prefix + "source-name=" + id,
        prefix + "fee-group-id=" + feeGroupId));
    if (terminal != null) {
      values.add(prefix + "terminal=" + terminal);
    }
    return values;
  }

  private ApplicationContextRunner with(List<String> values) {
    return runner.withPropertyValues(values.toArray(String[]::new));
  }

  @Test
  void 정상_설정은_시작된다() {
    with(validGroup(0, "PUS-P1P2")).run(context -> assertThat(context).hasNotFailed());
  }

  @Test
  void 최대요금_오타로_값이_빠지면_시작되지_않는다() {
    List<String> values = new ArrayList<>(validGroup(0, "PUS-P1P2"));
    values.removeIf(value -> value.endsWith("max-holiday=15000"));
    values.add("parking-fees.groups[0].small.max-holday=15000");

    with(values).run(context -> assertThat(context).hasFailed());
  }

  @Test
  void 요일_규칙이_없으면_시작되지_않는다() {
    List<String> values = new ArrayList<>(validGroup(0, "PUS-P1P2"));
    values.removeIf(value -> value.contains("day-rule"));

    with(values).run(context -> assertThat(context).hasFailed());
  }

  @Test
  void id가_없으면_시작되지_않는다() {
    List<String> values = new ArrayList<>(validGroup(0, "PUS-P1P2"));
    values.removeIf(value -> value.contains(".id="));

    with(values).run(context -> assertThat(context).hasFailed());
  }

  @Test
  void id가_중복되면_시작되지_않는다() {
    List<String> values = new ArrayList<>(validGroup(0, "PUS-P1P2"));
    values.addAll(validGroup(1, "PUS-P1P2"));

    with(values).run(context -> assertThat(context).hasFailed());
  }

  @Test
  void 요금표가_하나도_없으면_시작되지_않는다() {
    runner.run(context -> assertThat(context).hasFailed());
  }

  @Test
  void 주차장이_있는_정상_설정은_시작된다() {
    List<String> values = new ArrayList<>(validGroup(0, "PUS-P1P2"));
    values.addAll(lot(0, "PUS-P1", "PUS", null, "PUS-P1P2"));

    with(values).run(context -> assertThat(context).hasNotFailed());
  }

  @Test
  void 주차장의_요금표가_없으면_시작되지_않는다() {
    List<String> values = new ArrayList<>(validGroup(0, "PUS-P1P2"));
    values.addAll(lot(0, "PUS-P1", "PUS", null, "PUS-P1"));

    with(values).run(context -> assertThat(context).hasFailed());
  }

  @Test
  void 주차장의_요금표가_다른_공항_것이면_시작되지_않는다() {
    List<String> values = new ArrayList<>(validGroup(0, "PUS-P1P2"));
    values.addAll(lot(0, "GMP-DOM1", "GMP", null, "PUS-P1P2"));

    with(values).run(context -> assertThat(context).hasFailed());
  }

  @Test
  void 주차장_id가_중복되면_시작되지_않는다() {
    List<String> values = new ArrayList<>(validGroup(0, "PUS-P1P2"));
    values.addAll(lot(0, "PUS-P1", "PUS", null, "PUS-P1P2"));
    values.addAll(lot(1, "PUS-P1", "PUS", null, "PUS-P1P2"));

    with(values).run(context -> assertThat(context).hasFailed());
  }

  @Test
  void 터미널이_공항과_맞지_않으면_시작되지_않는다() {
    List<String> withTerminal = new ArrayList<>(validGroup(0, "PUS-P1P2"));
    withTerminal.addAll(lot(0, "PUS-P1", "PUS", "T1", "PUS-P1P2"));
    with(withTerminal).run(context -> assertThat(context).hasFailed());

    List<String> icnGroup = new ArrayList<>(validGroup(0, "ICN-SHORT"));
    icnGroup.replaceAll(value -> value.replace("airport=PUS", "airport=ICN"));
    List<String> withoutTerminal = new ArrayList<>(icnGroup);
    withoutTerminal.addAll(lot(0, "ICN-T1-SHORT-B1", "ICN", null, "ICN-SHORT"));
    with(withoutTerminal).run(context -> assertThat(context).hasFailed());

    List<String> valid = new ArrayList<>(icnGroup);
    valid.addAll(lot(0, "ICN-T1-SHORT-B1", "ICN", "T1", "ICN-SHORT"));
    with(valid).run(context -> assertThat(context).hasNotFailed());
  }
}
