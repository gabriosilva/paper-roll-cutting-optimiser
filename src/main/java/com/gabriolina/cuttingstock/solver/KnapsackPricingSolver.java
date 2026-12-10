package com.gabriolina.cuttingstock.solver;

import com.gabriolina.cuttingstock.model.CuttingPattern;
import com.gabriolina.cuttingstock.model.CuttingStockInstance;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Exact Branch-and-Bound solver for the cardinality-constrained Unbounded Knapsack pricing subproblem:
 *
 * <pre>
 *   maximize    sum_i (dual_i * a_i)
 *   subject to  sum_i (width_i * a_i) <= W
 *               sum_i a_i <= maxCutsPerRoll
 *               a_i in Z_{>= 0}
 * </pre>
 *
 * <p>Uses dual-density sorting with combined width-relaxation and cardinality-relaxation upper bounds,
 * solving industrial widths (e.g. W = 70,300+) exactly in microseconds without pseudo-polynomial DP tables.
 */
public class KnapsackPricingSolver {

    private static final double VALUE_EPS = 1e-12;

    public record PricingResult(CuttingPattern pattern, double objectiveValue) {}

    private record RankedItem(int originalIndex, int width, double dualValue, double density) {}

    public PricingResult solve(CuttingStockInstance instance, double[] dualPrices) {
        int n = instance.itemCount();
        if (dualPrices.length != n) {
            throw new IllegalArgumentException("dualPrices length mismatch: expected " + n);
        }

        List<RankedItem> candidates = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            if (dualPrices[i] > VALUE_EPS) {
                int w = instance.getItems().get(i).width();
                candidates.add(new RankedItem(i, w, dualPrices[i], dualPrices[i] / w));
            }
        }

        if (candidates.isEmpty()) {
            return new PricingResult(new CuttingPattern(new int[n], instance), 0.0);
        }

        candidates.sort(Comparator.comparingDouble(RankedItem::density).reversed());

        int m = candidates.size();
        int[] weights = new int[m];
        double[] values = new double[m];
        double[] densities = new double[m];
        int[] origIndices = new int[m];
        double[] suffixMaxValue = new double[m];

        for (int i = 0; i < m; i++) {
            RankedItem r = candidates.get(i);
            weights[i] = r.width();
            values[i] = r.dualValue();
            densities[i] = r.density();
            origIndices[i] = r.originalIndex();
        }
        suffixMaxValue[m - 1] = values[m - 1];
        for (int i = m - 2; i >= 0; i--) {
            suffixMaxValue[i] = Math.max(values[i], suffixMaxValue[i + 1]);
        }

        SearchState state = new SearchState(m);
        branchAndBound(
                0,
                instance.getStockWidth(),
                instance.getMaxCutsPerRoll(),
                0.0,
                weights,
                values,
                densities,
                suffixMaxValue,
                state
        );

        int[] patternCounts = new int[n];
        for (int i = 0; i < m; i++) {
            patternCounts[origIndices[i]] = state.bestCounts[i];
        }

        return new PricingResult(new CuttingPattern(patternCounts, instance), state.bestValue);
    }

    private static final class SearchState {
        final int[] currentCounts;
        final int[] bestCounts;
        double bestValue = 0.0;

        SearchState(int m) {
            this.currentCounts = new int[m];
            this.bestCounts = new int[m];
        }
    }

    private static void branchAndBound(
            int idx,
            int remainingWidth,
            int remainingCuts,
            double currentValue,
            int[] weights,
            double[] values,
            double[] densities,
            double[] suffixMaxValue,
            SearchState state
    ) {
        if (currentValue > state.bestValue + 1e-12) {
            state.bestValue = currentValue;
            System.arraycopy(state.currentCounts, 0, state.bestCounts, 0, state.currentCounts.length);
        }

        if (idx == weights.length || remainingWidth <= 0 || remainingCuts <= 0) {
            return;
        }

        // Valid upper bound: minimum of fractional width relaxation and cardinality relaxation
        double widthBound = remainingWidth * densities[idx];
        double cardBound = remainingCuts * suffixMaxValue[idx];
        double upperBound = currentValue + Math.min(widthBound, cardBound);
        if (upperBound <= state.bestValue + 1e-12) {
            return;
        }

        int maxTake = Math.min(remainingWidth / weights[idx], remainingCuts);
        for (int take = maxTake; take >= 0; take--) {
            state.currentCounts[idx] = take;
            branchAndBound(
                    idx + 1,
                    remainingWidth - take * weights[idx],
                    remainingCuts - take,
                    currentValue + take * values[idx],
                    weights,
                    values,
                    densities,
                    suffixMaxValue,
                    state
            );
        }
        state.currentCounts[idx] = 0;
    }
}
