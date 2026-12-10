package com.gabriolina.cuttingstock.model;

/**
 * Demand for a specific paper roll width.
 *
 * @param width  Roll width in integer units (e.g. tenths of mm, must be > 0).
 * @param demand Required number of rolls of this width (must be > 0).
 */
public record OrderItem(int width, int demand) {
    public OrderItem {
        if (width <= 0) {
            throw new IllegalArgumentException("Item width must be positive: " + width);
        }
        if (demand <= 0) {
            throw new IllegalArgumentException("Item demand must be positive: " + demand);
        }
    }
}
