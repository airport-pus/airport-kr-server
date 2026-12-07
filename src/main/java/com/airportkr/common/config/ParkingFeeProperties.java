package com.airportkr.common.config;

import com.airportkr.domain.airport.domain.Airport;
import com.airportkr.domain.airport.domain.Terminal;
import com.airportkr.domain.parking.presentation.dto.value.DayRule;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

// 주차요금표와 주차장 대응표 (resources/parking-fees.yml, docs/external-apis.md 3-5, 3-5-2, 3-6)
// 직접 관리하는 값이라 오타·누락이 있으면 서버가 시작되지 않게 검증한다 (값이 0으로 들어가면 무료로 계산됨)
@Getter
@Setter
@Validated
@Configuration
@ConfigurationProperties(prefix = "parking-fees")
public class ParkingFeeProperties {

  @Valid
  @NotEmpty
  private List<FeeGroup> groups = new ArrayList<>();

  // 주차장 현황 API의 주차장 이름 → 우리 주차장 ID·요금표
  @Valid
  private List<Lot> lots = new ArrayList<>();

  @AssertTrue(message = "요금표 id가 중복됩니다.")
  public boolean isGroupIdsUnique() {
    return isUnique(groups.stream().map(FeeGroup::getId).toList());
  }

  @AssertTrue(message = "주차장 id가 중복됩니다.")
  public boolean isLotIdsUnique() {
    return isUnique(lots.stream().map(Lot::getId).toList());
  }

  @AssertTrue(message = "한 공항에 같은 현황 API 이름이 두 번 있습니다.")
  public boolean isLotSourceNamesUnique() {
    return isUnique(lots.stream().map(lot -> lot.getAirport() + ":" + lot.getSourceName()).toList());
  }

  @AssertTrue(message = "주차장의 요금표가 같은 공항에 없습니다.")
  public boolean isLotFeeGroupsValid() {
    Set<String> groupKeys = groups.stream()
        .map(group -> group.getAirport() + ":" + group.getId())
        .collect(Collectors.toSet());
    return lots.stream().allMatch(lot -> groupKeys.contains(lot.getAirport() + ":" + lot.getFeeGroupId()));
  }

  // 터미널이 있는 공항(인천)은 터미널 필수, 없는 공항은 비워 둔다
  @AssertTrue(message = "주차장 터미널이 공항과 맞지 않습니다.")
  public boolean isLotTerminalsValid() {
    return lots.stream()
        .filter(lot -> lot.getAirport() != null)
        .allMatch(lot -> lot.getAirport().getTerminals().isEmpty()
            ? lot.getTerminal() == null
            : lot.getAirport().getTerminals().contains(lot.getTerminal()));
  }

  private static boolean isUnique(List<String> values) {
    List<String> nonNull = values.stream().filter(Objects::nonNull).toList();
    return nonNull.stream().distinct().count() == nonNull.size();
  }

  @Getter
  @Setter
  public static class FeeGroup {
    @NotBlank
    private String id;
    @NotNull
    private Airport airport;
    @NotBlank
    private String name;
    @NotNull
    private DayRule dayRule;
    @PositiveOrZero
    private int freeMinutes;
    @Valid
    @NotNull
    private Rate small;
    // 대형 요금이 없는 주차장은 null
    @Valid
    private Rate large;
  }

  @Getter
  @Setter
  public static class Rate {
    @Positive
    private int baseMinutes;
    @Positive
    private int baseFee;
    @Positive
    private int unitMinutes;
    @Positive
    private int unitFee;
    @Positive
    private int maxWeekday;
    @Positive
    private int maxHoliday;
  }

  @Getter
  @Setter
  public static class Lot {
    @NotBlank
    private String id;
    @NotNull
    private Airport airport;
    @NotBlank
    private String name;
    // 현황 API의 주차장 이름 (한국공항공사 parkingAirportCodeName, 인천 floor)
    @NotBlank
    private String sourceName;
    private Terminal terminal;
    @NotBlank
    private String feeGroupId;
  }
}
