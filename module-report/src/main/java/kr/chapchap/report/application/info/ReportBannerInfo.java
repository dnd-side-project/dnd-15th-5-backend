package kr.chapchap.report.application.info;

import java.time.LocalDateTime;
import java.time.YearMonth;

public record ReportBannerInfo(
        PreviousMonthReportInfo previousMonthReport,
        YearMonth latestAvailableYearMonth
) {

    public record PreviousMonthReportInfo(
            Long reportId,
            YearMonth yearMonth,
            LocalDateTime generatedAt,
            boolean isViewed
    ) {
    }
}
