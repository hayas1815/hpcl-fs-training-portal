package com.hpcl.fs.training.dto;

import java.util.List;

/** Dashboard KPIs and chart data. */
public final class DashboardDtos {
    private DashboardDtos() {
    }

    public record PendingProgrammeDto(
            String trainingTypeId,
            String name,
            Integer frequencyMonths,
            long pendingCount,
            long compliantCount,
            long totalEmployees,
            double pendingPercent) {
    }

    public record MonthlyPoint(String label, String monthKey, int sessions, int trained) {
    }

    public record DashboardDto(
            int totalEmployees,
            int totalSessions,
            int sessionsThisYear,
            long presentTotal,
            long awaitingTotal,
            long absentTotal,
            double passRate,
            double feedbackAverage,
            int totalFeedback,
            long pendingCompliance,
            int recurringProgrammes,
            List<PendingProgrammeDto> pendingByProgramme,
            List<MonthlyPoint> monthlyTrend,
            List<SessionDtos.SessionSummaryDto> recentSessions,
            List<SessionDtos.SessionSummaryDto> upcomingSessions) {
    }
}
