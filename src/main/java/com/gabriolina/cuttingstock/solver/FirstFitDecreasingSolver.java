package com.gabriolina.cuttingstock.solver;

import com.gabriolina.cuttingstock.model.CuttingPattern;
import com.gabriolina.cuttingstock.model.CuttingPlanResult;
import com.gabriolina.cuttingstock.model.CuttingStockInstance;
import com.gabriolina.cuttingstock.model.OrderItem;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Classic First-Fit Decreasing (FFD) greedy bin-packing heuristic baseline for 1D Cutting-Stock,
 * respecting both stock width and {@code maxCutsPerRoll}.
 */
public class FirstFitDecreasingSolver {

    private static final class OpenRoll {
        int remainingWidth;
        int cutsUsed;
        final int[] counts;

        OpenRoll(int stockWidth, int itemTypes) {
            this.remainingWidth = stockWidth;
            this.cutsUsed = 0;
            this.counts = new int[itemTypes];
        }
    }

    public CuttingPlanResult solve(CuttingStockInstance instance) {
        long startNanos = System.nanoTime();

        int n = instance.itemCount();
        int stockWidth = instance.getStockWidth();
        int maxCuts = instance.getMaxCutsPerRoll();

        // Instance items are already sorted descending by width
        List<OpenRoll> rolls = new ArrayList<>();

        for (int i = 0; i < n; i++) {
            OrderItem item = instance.getItems().get(i);
            int width = item.width();
            for (int k = 0; k < item.demand(); k++) {
                boolean placed = false;
                for (OpenRoll roll : rolls) {
                    if (roll.remainingWidth >= width && roll.cutsUsed < maxCuts) {
                        roll.remainingWidth -= width;
                        roll.cutsUsed++;
                        roll.counts[i]++;
                        placed = true;
                        break;
                    }
                }
                if (!placed) {
                    OpenRoll fresh = new OpenRoll(stockWidth, n);
                    fresh.remainingWidth -= width;
                    fresh.cutsUsed = 1;
                    fresh.counts[i] = 1;
                    rolls.add(fresh);
                }
            }
        }

        // Group identical roll layouts into pattern usages
        Map<CuttingPattern, Integer> patternCounts = new LinkedHashMap<>();
        for (OpenRoll roll : rolls) {
            CuttingPattern pattern = new CuttingPattern(roll.counts, instance);
            patternCounts.merge(pattern, 1, Integer::sum);
        }

        List<CuttingPlanResult.PatternUsage> usages = new ArrayList<>();
        for (Map.Entry<CuttingPattern, Integer> entry : patternCounts.entrySet()) {
            usages.add(new CuttingPlanResult.PatternUsage(entry.getKey(), entry.getValue()));
        }
        usages.sort(Comparator.comparingInt(CuttingPlanResult.PatternUsage::repetitions).reversed());

        double solveTimeMs = (System.nanoTime() - startNanos) / 1_000_000.0;
        return GilmoreGomorySolver.buildResult(
                "First-Fit Decreasing (FFD)",
                instance,
                usages,
                Double.NaN,
                0,
                usages.size(),
                solveTimeMs
        );
    }
}
