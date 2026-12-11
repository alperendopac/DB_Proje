package com.ceng454.market.service;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class ExcelDatasetImporterTest {

    @Test
    void parsesAll10000RowsFromSupermarketExcelFile() {
        File excelFile = new File("supermarket_inventory_data2.xlsx");
        assertTrue(excelFile.exists(), "supermarket_inventory_data2.xlsx should exist in workspace root");

        ExcelDatasetImporter importer = new ExcelDatasetImporter(null, null);
        List<ExcelDatasetImporter.ExcelRow> rows = importer.parseExcelFile(excelFile);

        assertEquals(10000, rows.size());

        ExcelDatasetImporter.ExcelRow first = rows.get(0);
        assertEquals("a8cf4d43-f0fc-43b0-a6f6-74f30b13b5db", first.productId());
        assertEquals("Juice", first.productName());
        assertEquals("Beverages", first.category());
        assertEquals("Mcdowell Group", first.supplier());
        assertEquals(new BigDecimal("89.94"), first.unitPrice());
        assertEquals(55, first.stockQuantity());
        assertEquals(34, first.reorderLevel());
        assertEquals(4, first.unitsSold());

        Set<String> categories = rows.stream()
                .map(ExcelDatasetImporter.ExcelRow::category)
                .collect(Collectors.toSet());
        assertEquals(9, categories.size());
    }
}
