package com.gabriolina.cuttingstock.model;

import java.util.List;

/**
 * Complete cutting plan solution with optimality bounds, waste telemetry, and solver metrics.
 */
public record CuttingPlanResult(
        String algorithm,
        int totalJumboRolls,
        double lpLowerBound,
        int materialLowerBound,
        int optimalityGapRolls,
        long totalTrimWaste,
        long totalOverproductionWidth,
        double utilizationPercent,
        int distinctPatternsUsed,
        int cgIterations,
        int columnsGenerated,
        double solveTimeMs,
        List<PatternUsage> patternUsages
) {
    public record PatternUsage(CuttingPattern pattern, int repetitions) {}

    public long totalWasteIncludingOverproduction() {
        return totalTrimWaste + totalOverproductionWidth;
    }
}
