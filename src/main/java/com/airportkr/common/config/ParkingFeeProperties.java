package com.airportkr.common.config;

import com.airportkr.domain.airport.domain.Airport;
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

// 주차요금표 (resources/parking-fees.yml, docs/external-apis.md 3-5, 3-5-2)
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

  @AssertTrue(message = "요금표 id가 중복됩니다.")
  public boolean isGroupIdsUnique() {
    List<String> ids = groups.stream().map(FeeGroup::getId).filter(Objects::nonNull).toList();
    return ids.stream().distinct().count() == ids.size();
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
}
