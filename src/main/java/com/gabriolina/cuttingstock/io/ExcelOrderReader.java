package com.gabriolina.cuttingstock.io;

import com.gabriolina.cuttingstock.model.CuttingStockInstance;
import com.gabriolina.cuttingstock.model.OrderItem;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads industrial paper-roll cutting orders from Excel (.xlsx) spreadsheets.
 *
 * <p>Expected sheet layout (matching {@code dados_de_exemplo.xlsx}):
 * <ul>
 *   <li>Row 4 (0-indexed row 3): Setup spec headers ({@code Larg Min}, {@code Larg Max}, {@code Máx. bob/tirada}, ...)</li>
 *   <li>Row 5 (0-indexed row 4): Setup spec integer values</li>
 *   <li>Row 8 (0-indexed row 7): Order headers ({@code OV}, {@code Item}, {@code Prioridade}, {@code Largura}, {@code Núm. Bobinas})</li>
 *   <li>Row 9+ (0-indexed row 8+): Order lines (blank rows are safely skipped)</li>
 * </ul>
 */
public class ExcelOrderReader {

    private static final int SPEC_HEADER_ROW = 3;
    private static final int SPEC_VALUE_ROW = 4;
    private static final int ORDER_START_ROW = 8;
    private static final int WIDTH_COL = 4;
    private static final int DEMAND_COL = 5;

    public CuttingStockInstance readFromResource(String resourcePath) throws IOException {
        try (InputStream is = getClass().getClassLoader().getResourceAsStream(resourcePath)) {
            if (is == null) {
                throw new IOException("Classpath resource not found: " + resourcePath);
            }
            return read(is, 0);
        }
    }

    public CuttingStockInstance readFromFile(Path path) throws IOException {
        try (InputStream is = Files.newInputStream(path)) {
            return read(is, 0);
        }
    }

    public CuttingStockInstance read(InputStream inputStream, int sheetIndex) throws IOException {
        DataFormatter formatter = new DataFormatter();
        try (Workbook workbook = new XSSFWorkbook(inputStream)) {
            Sheet sheet = workbook.getSheetAt(sheetIndex);

            Map<String, Integer> specs = parseSetupSpecs(sheet, formatter);
            Integer stockWidth = specs.get("Larg Max");
            if (stockWidth == null || stockWidth <= 0) {
                throw new IllegalArgumentException("Missing or invalid 'Larg Max' setup specification.");
            }
            int maxCuts = specs.getOrDefault("Máx. bob/tirada", Integer.MAX_VALUE);

            List<OrderItem> items = new ArrayList<>();
            for (int r = ORDER_START_ROW; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) {
                    continue;
                }
                String widthStr = cleanNumber(formatter.formatCellValue(row.getCell(WIDTH_COL)));
                String demandStr = cleanNumber(formatter.formatCellValue(row.getCell(DEMAND_COL)));
                if (widthStr.isEmpty() || demandStr.isEmpty()) {
                    continue;
                }
                int width = Integer.parseInt(widthStr);
                int demand = Integer.parseInt(demandStr);
                if (width > 0 && demand > 0) {
                    items.add(new OrderItem(width, demand));
                }
            }

            return new CuttingStockInstance(stockWidth, maxCuts, items);
        }
    }

    private static Map<String, Integer> parseSetupSpecs(Sheet sheet, DataFormatter formatter) {
        Row headerRow = sheet.getRow(SPEC_HEADER_ROW);
        Row valueRow = sheet.getRow(SPEC_VALUE_ROW);
        if (headerRow == null || valueRow == null) {
            throw new IllegalArgumentException("Missing setup specification rows in spreadsheet.");
        }

        Map<String, Integer> specs = new HashMap<>();
        for (Cell headerCell : headerRow) {
            String key = formatter.formatCellValue(headerCell).trim();
            if (key.isEmpty()) {
                continue;
            }
            Cell valueCell = valueRow.getCell(headerCell.getColumnIndex());
            if (valueCell != null) {
                String cleaned = cleanNumber(formatter.formatCellValue(valueCell));
                if (!cleaned.isEmpty()) {
                    specs.put(key, Integer.parseInt(cleaned));
                }
            }
        }
        return specs;
    }

    private static String cleanNumber(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim().replace(".", "").replace(",", "");
    }
}
