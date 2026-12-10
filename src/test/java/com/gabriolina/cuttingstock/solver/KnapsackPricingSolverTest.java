package com.gabriolina.cuttingstock.solver;

import com.gabriolina.cuttingstock.model.CuttingStockInstance;
import com.gabriolina.cuttingstock.model.OrderItem;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class KnapsackPricingSolverTest {

    private final KnapsackPricingSolver solver = new KnapsackPricingSolver();

    @Test
    void matchesBruteForceOptimumOnUnboundedKnapsack() {
        CuttingStockInstance instance = new CuttingStockInstance(100, List.of(
                new OrderItem(45, 10),
                new OrderItem(36, 10),
                new OrderItem(31, 10),
                new OrderItem(14, 10)
        ));
        double[] duals = {0.48, 0.39, 0.33, 0.16};

        KnapsackPricingSolver.PricingResult res = solver.solve(instance, duals);

        // Brute-force reference
        double bestBrute = 0.0;
        for (int a0 = 0; a0 <= 100 / 45; a0++) {
            for (int a1 = 0; a1 <= (100 - 45 * a0) / 36; a1++) {
                for (int a2 = 0; a2 <= (100 - 45 * a0 - 36 * a1) / 31; a2++) {
                    int a3 = (100 - 45 * a0 - 36 * a1 - 31 * a2) / 14;
                    double val = a0 * duals[0] + a1 * duals[1] + a2 * duals[2] + a3 * duals[3];
                    if (val > bestBrute) {
                        bestBrute = val;
                    }
                }
            }
        }

        assertEquals(bestBrute, res.objectiveValue(), 1e-9);
        assertTrue(res.pattern().getUsedWidth() <= 100);
    }

    @Test
    void enforcesMaxCutsPerRollConstraint() {
        CuttingStockInstance instance = new CuttingStockInstance(100, 3, List.of(
                new OrderItem(40, 10),
                new OrderItem(10, 10)
        ));
        // Item of width 10 has highest density (0.20 / 10 = 0.02 vs 0.50 / 40 = 0.0125),
        // but maxCutsPerRoll=3 caps total cuts so best is 2x40 + 1x10 = 1.20
        double[] duals = {0.50, 0.20};

        KnapsackPricingSolver.PricingResult res = solver.solve(instance, duals);
        assertTrue(res.pattern().getTotalCuts() <= 3);
        assertEquals(1.20, res.objectiveValue(), 1e-9);
        assertEquals(2, res.pattern().countAt(0));
        assertEquals(1, res.pattern().countAt(1));
    }

    @Test
    void handlesAllZeroDualPricesGracefully() {
        CuttingStockInstance instance = new CuttingStockInstance(100, List.of(new OrderItem(30, 5)));
        KnapsackPricingSolver.PricingResult res = solver.solve(instance, new double[]{0.0});
        assertEquals(0.0, res.objectiveValue(), 1e-9);
        assertEquals(0, res.pattern().getTotalCuts());
    }
}
