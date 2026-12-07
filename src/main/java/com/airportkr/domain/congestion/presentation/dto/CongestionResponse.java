package com.airportkr.domain.congestion.presentation.dto;

import com.airportkr.domain.airport.domain.Terminal;
import com.airportkr.domain.congestion.presentation.dto.value.CongestionLevel;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "출국장 혼잡도 응답 DTO")
public record CongestionResponse(
    @Schema(description = "공항 코드", example = "ICN") String airport,
    @Schema(description = "원본 데이터 기준 시각 (없으면 null)", example = "2026-12-07T20:59:08") LocalDateTime updatedAt,
    @Schema(description = "데이터 출처 일부가 실패했는지 (예: 인천 T1 실패)", example = "false") boolean partial,
    @Schema(description = "공항 전체 혼잡도 (인천은 두 터미널 중 높은 레벨)") Overall overall,
    @Schema(description = "터미널별 혼잡도 (인천만, 그 밖에는 null)") List<TerminalCongestion> terminals,
    @Schema(description = "구역별 혼잡도 (김포·김해·제주는 3구간, 인천은 출국장)") List<Area> areas
) {

  @Schema(name = "CongestionOverall", description = "전체 혼잡도")
  public record Overall(
      @Schema(description = "레벨 (0 미운영, 1 원활, 2 보통, 3 혼잡, 4 매우혼잡)", example = "1") int level,
      @Schema(description = "레벨 이름", example = "원활") String label,
      @Schema(description = "평균 대기시간 (분, 인천만)", example = "16") Integer waitMinutes
  ) {

    public static Overall of(CongestionLevel level, Integer waitMinutes) {
      return new Overall(level.getLevel(), level.getLabel(), waitMinutes);
    }
  }

  @Schema(name = "CongestionTerminal", description = "터미널 혼잡도")
  public record TerminalCongestion(
      @Schema(description = "터미널", example = "T1") Terminal terminal,
      @Schema(description = "레벨 (운영 중인 출국장 평균 대기시간 기준)", example = "1") int level,
      @Schema(description = "레벨 이름", example = "원활") String label,
      @Schema(description = "운영 중인 출국장 평균 대기시간 (분, 모두 미운영이면 null)", example = "16") Integer waitMinutes
  ) {

    public static TerminalCongestion of(Terminal terminal, CongestionLevel level, Integer waitMinutes) {
      return new TerminalCongestion(terminal, level.getLevel(), level.getLabel(), waitMinutes);
    }
  }

  @Schema(name = "CongestionArea", description = "구역 혼잡도")
  public record Area(
      @Schema(description = "구역 ID", example = "T1-DG3_E") String id,
      @Schema(description = "구역 이름", example = "출국장 3 동편") String name,
      @Schema(description = "터미널 (인천만, 그 밖에는 null)", example = "T1") Terminal terminal,
      @Schema(description = "레벨 (0 미운영, 1 원활, 2 보통, 3 혼잡, 4 매우혼잡)", example = "2") int level,
      @Schema(description = "레벨 이름", example = "보통") String label,
      @Schema(description = "대기시간 (분, 인천만, 미운영이면 null)", example = "22") Integer waitMinutes,
      @Schema(description = "대기 인원 (인천만, 미운영이면 null)", example = "103") Integer waitingCount,
      @Schema(description = "운영시간 (인천만, 없으면 null)", example = "00:00~24:00") String operatingHours
  ) {
  }
}
