package com.gabriolina.cuttingstock;

import com.gabriolina.cuttingstock.io.ExcelOrderReader;
import com.gabriolina.cuttingstock.model.CuttingPlanResult;
import com.gabriolina.cuttingstock.model.CuttingStockInstance;
import com.gabriolina.cuttingstock.model.OrderItem;
import com.gabriolina.cuttingstock.solver.FirstFitDecreasingSolver;
import com.gabriolina.cuttingstock.solver.GilmoreGomorySolver;

import java.nio.file.Path;
import java.util.StringJoiner;

/**
 * Command-line runner comparing Gilmore-Gomory Column Generation + SCIP MIP against
 * First-Fit Decreasing (FFD) on an Excel cutting-stock order file.
 */
public class CuttingStockCli {

    public static void main(String[] args) throws Exception {
        ExcelOrderReader reader = new ExcelOrderReader();
        CuttingStockInstance instance = (args.length > 0)
                ? reader.readFromFile(Path.of(args[0]))
                : reader.readFromResource("data/dados_de_exemplo.xlsx");

        GilmoreGomorySolver cgSolver = new GilmoreGomorySolver();
        FirstFitDecreasingSolver ffdSolver = new FirstFitDecreasingSolver();

        CuttingPlanResult cgResult = cgSolver.solve(instance);
        CuttingPlanResult ffdResult = ffdSolver.solve(instance);

        System.out.printf("Instance: W=%d, maxCuts=%d, uniqueWidths=%d, totalRolls=%d, materialLB=%d%n%n",
                instance.getStockWidth(), instance.getMaxCutsPerRoll(),
                instance.itemCount(), instance.totalRequiredRolls(), instance.materialLowerBoundRolls());

        printSummary(cgResult);
        printSummary(ffdResult);

        System.out.println("\nOptimal Cutting Patterns (Gilmore-Gomory CG + MIP):");
        int idx = 1;
        for (CuttingPlanResult.PatternUsage usage : cgResult.patternUsages()) {
            StringJoiner cuts = new StringJoiner(" + ");
            for (int i = 0; i < instance.itemCount(); i++) {
                int c = usage.pattern().countAt(i);
                if (c > 0) {
                    OrderItem item = instance.getItems().get(i);
                    cuts.add(c + "x" + item.width());
                }
            }
            System.out.printf("  #%02d | %4d rolls | %-40s | used=%d | trim=%d%n",
                    idx++, usage.repetitions(), cuts, usage.pattern().getUsedWidth(), usage.pattern().getTrimWaste());
        }
    }

    private static void printSummary(CuttingPlanResult r) {
        System.out.printf(
                "  %-30s | rolls=%4d | lpLB=%8.2f | gap=%d | patterns=%2d | util=%.2f%% | trim=%d | time=%.1f ms%n",
                r.algorithm(), r.totalJumboRolls(), r.lpLowerBound(), r.optimalityGapRolls(),
                r.distinctPatternsUsed(), r.utilizationPercent(), r.totalTrimWaste(), r.solveTimeMs()
        );
    }
}
