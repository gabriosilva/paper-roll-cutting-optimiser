package com.gabriolina.cuttingstock.solver;

import com.gabriolina.cuttingstock.io.ExcelOrderReader;
import com.gabriolina.cuttingstock.model.CuttingPlanResult;
import com.gabriolina.cuttingstock.model.CuttingStockInstance;
import com.gabriolina.cuttingstock.model.OrderItem;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GilmoreGomorySolverTest {

    @Test
    void solvesClassicTextbookCspToProvenGlobalOptimality() {
        // Classic Gilmore-Gomory benchmark: W=100, known global optimum = 453 rolls
        CuttingStockInstance instance = new CuttingStockInstance(100, List.of(
                new OrderItem(45, 97),
                new OrderItem(36, 610),
                new OrderItem(31, 395),
                new OrderItem(14, 211)
        ));

        CuttingPlanResult cg = new GilmoreGomorySolver().solve(instance);
        CuttingPlanResult ffd = new FirstFitDecreasingSolver().solve(instance);

        assertEquals(453, cg.totalJumboRolls(), "Should reach proven global optimum of 453 rolls");
        assertEquals(0, cg.optimalityGapRolls(), "Integrality gap should be 0 (provably optimal)");
        assertTrue(cg.totalJumboRolls() <= ffd.totalJumboRolls());
        assertTrue(cg.utilizationPercent() > 91.0);
    }

    @Test
    void solvesRealIndustrialExampleDatasetAndBeatsFfd() throws Exception {
        CuttingStockInstance instance = new ExcelOrderReader().readFromResource("data/dados_de_exemplo.xlsx");

        CuttingPlanResult cg = new GilmoreGomorySolver().solve(instance);
        CuttingPlanResult cgSetupMin = new GilmoreGomorySolver(0.05).solve(instance);
        CuttingPlanResult ffd = new FirstFitDecreasingSolver().solve(instance);

        // Feasibility & optimality checks
        assertTrue(cg.totalJumboRolls() >= Math.ceil(cg.lpLowerBound() - 1e-9));
        assertTrue(cg.optimalityGapRolls() <= 1, "1D CSP should satisfy MIRUP (gap <= 1), got " + cg.optimalityGapRolls());
        assertTrue(cg.totalJumboRolls() < ffd.totalJumboRolls(),
                "Gilmore-Gomory (" + cg.totalJumboRolls() + ") should beat FFD (" + ffd.totalJumboRolls() + ")");
        assertTrue(cgSetupMin.distinctPatternsUsed() <= cg.distinctPatternsUsed() + 1);

        int rollsSaved = ffd.totalJumboRolls() - cg.totalJumboRolls();
        System.out.printf(
                "%n=== Industrial Example Benchmark (W=%d, 9 widths, 3690 rolls, materialLB=%d) ===%n" +
                "  Gilmore-Gomory CG + MIP:          rolls=%4d | lpLB=%7.2f | gap=%d | patterns=%2d | util=%.2f%% | cgIter=%2d | cols=%2d | time=%.1f ms%n" +
                "  Gilmore-Gomory + Setup Penalty:   rolls=%4d | lpLB=%7.2f | gap=%d | patterns=%2d | util=%.2f%% | cgIter=%2d | cols=%2d | time=%.1f ms%n" +
                "  First-Fit Decreasing (Baseline):  rolls=%4d | lpLB=    N/A | gap=- | patterns=%2d | util=%.2f%% | time=%.1f ms%n" +
                "  Jumbo rolls saved vs FFD: %d rolls (%.2f%% material waste reduction)%n%n",
                instance.getStockWidth(), instance.materialLowerBoundRolls(),
                cg.totalJumboRolls(), cg.lpLowerBound(), cg.optimalityGapRolls(), cg.distinctPatternsUsed(),
                cg.utilizationPercent(), cg.cgIterations(), cg.columnsGenerated(), cg.solveTimeMs(),
                cgSetupMin.totalJumboRolls(), cgSetupMin.lpLowerBound(), cgSetupMin.optimalityGapRolls(),
                cgSetupMin.distinctPatternsUsed(), cgSetupMin.utilizationPercent(), cgSetupMin.cgIterations(),
                cgSetupMin.columnsGenerated(), cgSetupMin.solveTimeMs(),
                ffd.totalJumboRolls(), ffd.distinctPatternsUsed(), ffd.utilizationPercent(), ffd.solveTimeMs(),
                rollsSaved,
                100.0 * (ffd.totalWasteIncludingOverproduction() - cg.totalWasteIncludingOverproduction())
                        / Math.max(1.0, ffd.totalWasteIncludingOverproduction())
        );
    }

    @Test
    void respectsMaxCutsPerRollKnifeConstraintInFullPipeline() {
        CuttingStockInstance instance = new CuttingStockInstance(100, 3, List.of(
                new OrderItem(35, 30),
                new OrderItem(25, 40),
                new OrderItem(20, 50)
        ));

        CuttingPlanResult res = new GilmoreGomorySolver().solve(instance);
        for (CuttingPlanResult.PatternUsage usage : res.patternUsages()) {
            assertTrue(usage.pattern().getTotalCuts() <= 3,
                    "Pattern exceeded maxCutsPerRoll=3: " + usage.pattern());
        }
    }
}
