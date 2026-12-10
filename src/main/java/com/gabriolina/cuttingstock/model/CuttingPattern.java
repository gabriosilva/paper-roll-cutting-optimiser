package com.gabriolina.cuttingstock.model;

import java.util.Arrays;

/**
 * Immutable 1D cutting pattern describing how many rolls of each item width are cut from one jumbo roll.
 */
public final class CuttingPattern {

    private final int[] counts;
    private final int usedWidth;
    private final int trimWaste;
    private final int totalCuts;

    public CuttingPattern(int[] counts, CuttingStockInstance instance) {
        if (counts.length != instance.itemCount()) {
            throw new IllegalArgumentException("Pattern length does not match instance item count.");
        }
        this.counts = Arrays.copyOf(counts, counts.length);

        int used = 0;
        int cuts = 0;
        for (int i = 0; i < counts.length; i++) {
            if (counts[i] < 0) {
                throw new IllegalArgumentException("Pattern count cannot be negative at index " + i);
            }
            used += counts[i] * instance.getItems().get(i).width();
            cuts += counts[i];
        }
        if (used > instance.getStockWidth()) {
            throw new IllegalArgumentException(
                    "Infeasible pattern: usedWidth=" + used + " exceeds stockWidth=" + instance.getStockWidth()
            );
        }
        if (cuts > instance.getMaxCutsPerRoll()) {
            throw new IllegalArgumentException(
                    "Infeasible pattern: totalCuts=" + cuts + " exceeds maxCutsPerRoll=" + instance.getMaxCutsPerRoll()
            );
        }

        this.usedWidth = used;
        this.trimWaste = instance.getStockWidth() - used;
        this.totalCuts = cuts;
    }

    public int countAt(int itemIndex) {
        return counts[itemIndex];
    }

    public int[] getCounts() {
        return Arrays.copyOf(counts, counts.length);
    }

    public int getUsedWidth() {
        return usedWidth;
    }

    public int getTrimWaste() {
        return trimWaste;
    }

    public int getTotalCuts() {
        return totalCuts;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof CuttingPattern other)) return false;
        return Arrays.equals(counts, other.counts);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(counts);
    }

    @Override
    public String toString() {
        return "CuttingPattern{counts=" + Arrays.toString(counts)
                + ", used=" + usedWidth + ", waste=" + trimWaste + "}";
    }
}
