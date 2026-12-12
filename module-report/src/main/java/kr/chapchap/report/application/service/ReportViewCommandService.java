package kr.chapchap.report.application.service;

import kr.chapchap.core.exception.BusinessException;
import kr.chapchap.report.application.command.MarkReportViewedCommand;
import kr.chapchap.report.domain.entity.Report;
import kr.chapchap.report.domain.repository.ReportRepository;
import kr.chapchap.report.exception.ReportErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

@RequiredArgsConstructor
@Transactional
@Service
public class ReportViewCommandService {

    private final ReportRepository reportRepository;
    private final Clock clock;

    public void markAsViewed(MarkReportViewedCommand command) {
        Report report = reportRepository.findByIdAndUserId(command.reportId(), command.userId())
                .orElseThrow(() -> new BusinessException(ReportErrorCode.REPORT_NOT_FOUND));

        report.markAsViewed(LocalDateTime.now(clock));
    }
}
