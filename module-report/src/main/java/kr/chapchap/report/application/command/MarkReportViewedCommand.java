package kr.chapchap.report.application.command;

public record MarkReportViewedCommand(
        Long userId,
        Long reportId
) {
}
