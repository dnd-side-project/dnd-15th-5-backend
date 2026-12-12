package kr.chapchap.report.application.service;

import kr.chapchap.report.application.info.ReportBannerInfo;
import kr.chapchap.report.domain.entity.Report;
import kr.chapchap.report.domain.repository.ReportRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.YearMonth;

@RequiredArgsConstructor
@Transactional(readOnly = true)
@Service
public class ReportBannerQueryService {

    private final ReportRepository reportRepository;
    private final Clock clock;

    public ReportBannerInfo getBanner(Long userId) {
        YearMonth previousMonth = YearMonth.now(clock).minusMonths(1);

        ReportBannerInfo.PreviousMonthReportInfo previousMonthReport = reportRepository
                .findByUserIdAndReportMonth(userId, previousMonth.atDay(1))
                .map(report -> toPreviousMonthReportInfo(report, previousMonth))
                .orElse(null);

        YearMonth latestAvailableYearMonth = reportRepository.findTopByUserIdOrderByReportMonthDesc(userId)
                .map(report -> YearMonth.from(report.getReportMonth()))
                .orElse(null);

        return new ReportBannerInfo(previousMonthReport, latestAvailableYearMonth);
    }

    private ReportBannerInfo.PreviousMonthReportInfo toPreviousMonthReportInfo(Report report, YearMonth yearMonth) {
        return new ReportBannerInfo.PreviousMonthReportInfo(
                report.getId(), yearMonth, report.getCreatedAt(), report.isViewed()
        );
    }
}
