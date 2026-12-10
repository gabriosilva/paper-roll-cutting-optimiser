package com.gabriolina.cuttingstock.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Validated 1D Cutting-Stock Problem (CSP) instance with aggregated unique widths.
 */
public final class CuttingStockInstance {

    private final int stockWidth;
    private final int maxCutsPerRoll;
    private final List<OrderItem> items;

    public CuttingStockInstance(int stockWidth, int maxCutsPerRoll, List<OrderItem> rawItems) {
        if (stockWidth <= 0) {
            throw new IllegalArgumentException("stockWidth must be > 0: " + stockWidth);
        }
        if (maxCutsPerRoll <= 0) {
            throw new IllegalArgumentException("maxCutsPerRoll must be > 0: " + maxCutsPerRoll);
        }
        if (rawItems == null || rawItems.isEmpty()) {
            throw new IllegalArgumentException("At least one order item is required.");
        }

        // Aggregate duplicate widths cleanly and sort descending by width
        Map<Integer, Integer> demandByWidth = new LinkedHashMap<>();
        for (OrderItem item : rawItems) {
            if (item.width() > stockWidth) {
                throw new IllegalArgumentException(
                        "Item width " + item.width() + " exceeds jumbo stockWidth " + stockWidth
                );
            }
            demandByWidth.merge(item.width(), item.demand(), Integer::sum);
        }

        List<OrderItem> aggregated = new ArrayList<>(demandByWidth.size());
        for (Map.Entry<Integer, Integer> entry : demandByWidth.entrySet()) {
            aggregated.add(new OrderItem(entry.getKey(), entry.getValue()));
        }
        aggregated.sort(Comparator.comparingInt(OrderItem::width).reversed());

        this.stockWidth = stockWidth;
        this.maxCutsPerRoll = maxCutsPerRoll;
        this.items = Collections.unmodifiableList(aggregated);
    }

    public CuttingStockInstance(int stockWidth, List<OrderItem> rawItems) {
        this(stockWidth, Integer.MAX_VALUE, rawItems);
    }

    public int getStockWidth() {
        return stockWidth;
    }

    public int getMaxCutsPerRoll() {
        return maxCutsPerRoll;
    }

    public List<OrderItem> getItems() {
        return items;
    }

    public int itemCount() {
        return items.size();
    }

    public long totalRequiredWidth() {
        long sum = 0L;
        for (OrderItem item : items) {
            sum += (long) item.width() * item.demand();
        }
        return sum;
    }

    public int totalRequiredRolls() {
        int sum = 0;
        for (OrderItem item : items) {
            sum += item.demand();
        }
        return sum;
    }

    /**
     * Trivial continuous material lower bound: ceil(sum(w_i * d_i) / W).
     */
    public int materialLowerBoundRolls() {
        long totalWidth = totalRequiredWidth();
        return (int) ((totalWidth + stockWidth - 1) / stockWidth);
    }
}
