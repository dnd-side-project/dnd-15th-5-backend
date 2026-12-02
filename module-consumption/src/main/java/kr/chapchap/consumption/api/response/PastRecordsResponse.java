package kr.chapchap.consumption.api.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "로그인한 사용자의 과거 소비기록 보유 여부")
public record PastRecordsResponse(
        @Schema(description = "한국 시간 기준 오늘보다 소비일이 앞선 기록이 하나라도 남아 있으면 true", example = "true")
        boolean hasPastRecords
) {
}
