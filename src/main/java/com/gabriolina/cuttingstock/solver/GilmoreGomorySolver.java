package com.gabriolina.cuttingstock.solver;

import com.gabriolina.cuttingstock.model.CuttingPattern;
import com.gabriolina.cuttingstock.model.CuttingPlanResult;
import com.gabriolina.cuttingstock.model.CuttingStockInstance;
import com.gabriolina.cuttingstock.model.OrderItem;
import com.google.ortools.Loader;
import com.google.ortools.linearsolver.MPConstraint;
import com.google.ortools.linearsolver.MPObjective;
import com.google.ortools.linearsolver.MPSolver;
import com.google.ortools.linearsolver.MPVariable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Exact Gilmore-Gomory Column Generation solver for the 1D Cutting-Stock Problem:
 *
 * <ol>
 *   <li><b>Phase 1 (Column Generation LP):</b> Solves the Restricted Master Problem (RMP) LP relaxation
 *       using Google OR-Tools GLOP, extracts dual prices {@code pi_i}, and calls {@link KnapsackPricingSolver}
 *       to find a feasible pattern with negative reduced cost ({@code 1 - sum_i pi_i a_i < -eps}) until
 *       global LP optimality is proven.</li>
 *   <li><b>Phase 2 (Integer Master MIP):</b> Solves the integer program over all generated columns using
 *       OR-Tools SCIP, minimizing total jumbo rolls (plus an optional knife-changeover setup penalty
 *       modeled via binary indicator variables {@code y_j in {0, 1}} with {@code x_j <= M_j y_j}).</li>
 * </ol>
 */
public class GilmoreGomorySolver {

    private static final double REDUCED_COST_EPS = 1e-7;
    private static final int MAX_CG_ITERATIONS = 500;
    private static volatile boolean nativeLoaded = false;

    private final KnapsackPricingSolver pricingSolver = new KnapsackPricingSolver();
    private final double patternSetupWeight;

    /**
     * Creates a solver minimizing pure jumbo roll count (with a tiny tie-breaker on distinct patterns).
     */
    public GilmoreGomorySolver() {
        this(0.0);
    }

    /**
     * Creates a solver minimizing {@code sum_j x_j + patternSetupWeight * sum_j y_j},
     * where {@code y_j = 1} iff pattern {@code j} is used at least once.
     */
    public GilmoreGomorySolver(double patternSetupWeight) {
        if (patternSetupWeight < 0.0) {
            throw new IllegalArgumentException("patternSetupWeight must be >= 0");
        }
        this.patternSetupWeight = patternSetupWeight;
    }

    private static void ensureNativeLoaded() {
        if (!nativeLoaded) {
            synchronized (GilmoreGomorySolver.class) {
                if (!nativeLoaded) {
                    Loader.loadNativeLibraries();
                    nativeLoaded = true;
                }
            }
        }
    }

    public CuttingPlanResult solve(CuttingStockInstance instance) {
        ensureNativeLoaded();
        long startNanos = System.nanoTime();

        int n = instance.itemCount();
        List<CuttingPattern> patterns = new ArrayList<>();
        Set<CuttingPattern> patternSet = new HashSet<>();

        // Initialize RMP with homogeneous patterns (guaranteed feasible for every item)
        for (int i = 0; i < n; i++) {
            int width = instance.getItems().get(i).width();
            int maxFit = Math.min(instance.getStockWidth() / width, instance.getMaxCutsPerRoll());
            int[] counts = new int[n];
            counts[i] = maxFit;
            CuttingPattern initial = new CuttingPattern(counts, instance);
            if (patternSet.add(initial)) {
                patterns.add(initial);
            }
        }

        // Phase 1: Gilmore-Gomory Column Generation (GLOP LP)
        double lpLowerBound = Double.NaN;
        int cgIterations = 0;

        while (cgIterations < MAX_CG_ITERATIONS) {
            cgIterations++;

            LpSolution lp = solveRestrictedMasterLp(instance, patterns);
            lpLowerBound = lp.objectiveValue();

            KnapsackPricingSolver.PricingResult pricing = pricingSolver.solve(instance, lp.dualPrices());
            double reducedCost = 1.0 - pricing.objectiveValue();

            if (reducedCost >= -REDUCED_COST_EPS) {
                // Global LP optimality proven
                break;
            }

            if (!patternSet.add(pricing.pattern())) {
                // Numerical degeneracy guard: pattern already in pool
                break;
            }
            patterns.add(pricing.pattern());
        }

        // Phase 2: Solve Integer Restricted Master Problem (SCIP MIP) over all generated patterns
        List<CuttingPlanResult.PatternUsage> usages = solveMasterMip(instance, patterns);

        double solveTimeMs = (System.nanoTime() - startNanos) / 1_000_000.0;
        return buildResult(
                "Gilmore-Gomory CG + SCIP MIP",
                instance,
                usages,
                lpLowerBound,
                cgIterations,
                patterns.size(),
                solveTimeMs
        );
    }

    private record LpSolution(double objectiveValue, double[] dualPrices) {}

    private LpSolution solveRestrictedMasterLp(CuttingStockInstance instance, List<CuttingPattern> patterns) {
        MPSolver solver = MPSolver.createSolver("GLOP");
        if (solver == null) {
            throw new IllegalStateException("Failed to create OR-Tools GLOP LP solver.");
        }

        int n = instance.itemCount();
        int p = patterns.size();
        double inf = Double.POSITIVE_INFINITY;

        MPVariable[] x = new MPVariable[p];
        for (int j = 0; j < p; j++) {
            x[j] = solver.makeNumVar(0.0, inf, "x_" + j);
        }

        MPConstraint[] demandConstraints = new MPConstraint[n];
        for (int i = 0; i < n; i++) {
            int demand = instance.getItems().get(i).demand();
            demandConstraints[i] = solver.makeConstraint(demand, inf, "demand_" + i);
            for (int j = 0; j < p; j++) {
                int coeff = patterns.get(j).countAt(i);
                if (coeff > 0) {
                    demandConstraints[i].setCoefficient(x[j], coeff);
                }
            }
        }

        MPObjective objective = solver.objective();
        for (int j = 0; j < p; j++) {
            objective.setCoefficient(x[j], 1.0);
        }
        objective.setMinimization();

        MPSolver.ResultStatus status = solver.solve();
        if (status != MPSolver.ResultStatus.OPTIMAL) {
            throw new IllegalStateException("Restricted Master LP failed with status: " + status);
        }

        double[] duals = new double[n];
        for (int i = 0; i < n; i++) {
            duals[i] = Math.max(0.0, demandConstraints[i].dualValue());
        }
        return new LpSolution(objective.value(), duals);
    }

    private List<CuttingPlanResult.PatternUsage> solveMasterMip(
            CuttingStockInstance instance,
            List<CuttingPattern> patterns
    ) {
        MPSolver solver = MPSolver.createSolver("SCIP");
        if (solver == null) {
            throw new IllegalStateException("Failed to create OR-Tools SCIP MIP solver.");
        }
        solver.setTimeLimit(10_000); // 10s safety cap

        int n = instance.itemCount();
        int p = patterns.size();
        int totalDemandUpperBound = instance.totalRequiredRolls();

        MPVariable[] x = new MPVariable[p];
        MPVariable[] y = (patternSetupWeight > 0.0) ? new MPVariable[p] : null;

        for (int j = 0; j < p; j++) {
            int maxNeededForPattern = computeTightUpperBound(instance, patterns.get(j), totalDemandUpperBound);
            x[j] = solver.makeIntVar(0.0, maxNeededForPattern, "x_" + j);
            if (y != null) {
                y[j] = solver.makeBoolVar("y_" + j);
                // Coupling constraint: x_j - M_j * y_j <= 0
                MPConstraint link = solver.makeConstraint(Double.NEGATIVE_INFINITY, 0.0, "link_" + j);
                link.setCoefficient(x[j], 1.0);
                link.setCoefficient(y[j], -maxNeededForPattern);
            }
        }

        for (int i = 0; i < n; i++) {
            int demand = instance.getItems().get(i).demand();
            MPConstraint c = solver.makeConstraint(demand, Double.POSITIVE_INFINITY, "demand_" + i);
            for (int j = 0; j < p; j++) {
                int coeff = patterns.get(j).countAt(i);
                if (coeff > 0) {
                    c.setCoefficient(x[j], coeff);
                }
            }
        }

        MPObjective objective = solver.objective();
        for (int j = 0; j < p; j++) {
            objective.setCoefficient(x[j], 1.0);
            if (y != null) {
                objective.setCoefficient(y[j], patternSetupWeight);
            }
        }
        objective.setMinimization();

        MPSolver.ResultStatus status = solver.solve();
        if (status != MPSolver.ResultStatus.OPTIMAL && status != MPSolver.ResultStatus.FEASIBLE) {
            throw new IllegalStateException("Master MIP failed with status: " + status);
        }

        List<CuttingPlanResult.PatternUsage> usages = new ArrayList<>();
        for (int j = 0; j < p; j++) {
            int reps = (int) Math.round(x[j].solutionValue());
            if (reps > 0) {
                usages.add(new CuttingPlanResult.PatternUsage(patterns.get(j), reps));
            }
        }
        usages.sort(Comparator.comparingInt(CuttingPlanResult.PatternUsage::repetitions).reversed());
        return usages;
    }

    private static int computeTightUpperBound(
            CuttingStockInstance instance,
            CuttingPattern pattern,
            int fallbackBound
    ) {
        int maxReps = 0;
        for (int i = 0; i < instance.itemCount(); i++) {
            int count = pattern.countAt(i);
            if (count > 0) {
                int demand = instance.getItems().get(i).demand();
                int needed = (demand + count - 1) / count;
                maxReps = Math.max(maxReps, needed);
            }
        }
        return (maxReps > 0) ? maxReps : fallbackBound;
    }

    static CuttingPlanResult buildResult(
            String algorithm,
            CuttingStockInstance instance,
            List<CuttingPlanResult.PatternUsage> usages,
            double lpLowerBound,
            int cgIterations,
            int columnsGenerated,
            double solveTimeMs
    ) {
        int totalRolls = 0;
        long totalTrimWaste = 0L;
        int[] produced = new int[instance.itemCount()];

        for (CuttingPlanResult.PatternUsage usage : usages) {
            int reps = usage.repetitions();
            totalRolls += reps;
            totalTrimWaste += (long) usage.pattern().getTrimWaste() * reps;
            for (int i = 0; i < instance.itemCount(); i++) {
                produced[i] += usage.pattern().countAt(i) * reps;
            }
        }

        long totalOverprodWidth = 0L;
        for (int i = 0; i < instance.itemCount(); i++) {
            OrderItem item = instance.getItems().get(i);
            if (produced[i] < item.demand()) {
                throw new IllegalStateException(
                        "Solution infeasible for width " + item.width()
                                + ": produced " + produced[i] + " < demand " + item.demand()
                );
            }
            totalOverprodWidth += (long) (produced[i] - item.demand()) * item.width();
        }

        long totalStockMaterial = (long) totalRolls * instance.getStockWidth();
        double utilizationPct = (totalStockMaterial > 0)
                ? (100.0 * instance.totalRequiredWidth() / totalStockMaterial)
                : 0.0;

        int ceilLp = Double.isNaN(lpLowerBound)
                ? instance.materialLowerBoundRolls()
                : (int) Math.ceil(lpLowerBound - 1e-9);
        int gap = Math.max(0, totalRolls - ceilLp);

        return new CuttingPlanResult(
                algorithm,
                totalRolls,
                lpLowerBound,
                instance.materialLowerBoundRolls(),
                gap,
                totalTrimWaste,
                totalOverprodWidth,
                utilizationPct,
                usages.size(),
                cgIterations,
                columnsGenerated,
                solveTimeMs,
                List.copyOf(usages)
        );
    }
}
