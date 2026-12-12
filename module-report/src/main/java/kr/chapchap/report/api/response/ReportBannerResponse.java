package kr.chapchap.report.api.response;

import kr.chapchap.report.application.info.ReportBannerInfo;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public record ReportBannerResponse(
        PreviousMonthReportResponse previousMonthReport,
        String latestAvailableYearMonth
) {

    private static final DateTimeFormatter YEAR_MONTH_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM");

    public static ReportBannerResponse from(ReportBannerInfo info) {
        return new ReportBannerResponse(
                PreviousMonthReportResponse.from(info.previousMonthReport()),
                info.latestAvailableYearMonth() != null ? info.latestAvailableYearMonth().format(YEAR_MONTH_FORMAT) : null
        );
    }

    public record PreviousMonthReportResponse(
            Long reportId,
            String yearMonth,
            LocalDateTime generatedAt,
            boolean isViewed
    ) {

        public static PreviousMonthReportResponse from(ReportBannerInfo.PreviousMonthReportInfo info) {
            if (info == null) {
                return null;
            }
            return new PreviousMonthReportResponse(
                    info.reportId(), info.yearMonth().format(YEAR_MONTH_FORMAT), info.generatedAt(), info.isViewed()
            );
        }
    }
}
