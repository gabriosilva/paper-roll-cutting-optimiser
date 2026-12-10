package com.gabriolina.cuttingstock.io;

import com.gabriolina.cuttingstock.model.CuttingStockInstance;
import com.gabriolina.cuttingstock.model.OrderItem;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ExcelOrderReaderTest {

    @Test
    void readsSanitizedPublicExampleSpreadsheetAccurately() throws Exception {
        ExcelOrderReader reader = new ExcelOrderReader();
        CuttingStockInstance instance = reader.readFromResource("data/dados_de_exemplo.xlsx");

        assertEquals(70300, instance.getStockWidth());
        assertEquals(70, instance.getMaxCutsPerRoll());
        assertEquals(9, instance.itemCount(), "10 rows with duplicate width 19900 should aggregate to 9 unique widths");
        assertEquals(3690, instance.totalRequiredRolls());
        assertEquals(1158, instance.materialLowerBoundRolls());

        // Verify duplicate width 19900 (150 + 440) was properly aggregated to 590
        OrderItem width19900 = instance.getItems().stream()
                .filter(i -> i.width() == 19900)
                .findFirst()
                .orElseThrow();
        assertEquals(590, width19900.demand());
    }
}
