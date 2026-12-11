package com.ceng454.market.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamReader;
import java.io.File;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Streams supermarket_inventory_data2.xlsx directly using standard Java ZipFile + StAX XML
 * and loads Categories, Suppliers, Products, Stock Movements, and Historical Sales
 * using manual PostgreSQL SQL statements.
 */
@Service
public class ExcelDatasetImporter {

    private final JdbcTemplate jdbcTemplate;
    private final AuditService auditService;

    @Value("${app.dataset.path:supermarket_inventory_data2.xlsx}")
    private String datasetPath;

    public ExcelDatasetImporter(JdbcTemplate jdbcTemplate, AuditService auditService) {
        this.jdbcTemplate = jdbcTemplate;
        this.auditService = auditService;
    }

    public record ExcelRow(
            LocalDate snapshotDate,
            String productId,
            String productName,
            String category,
            String supplier,
            BigDecimal unitPrice,
            int stockQuantity,
            int reorderLevel,
            int unitsSold,
            BigDecimal salesValue,
            LocalDate lastSoldDate,
            LocalDate lastRestockDate,
            String deliveryStatus
    ) {}

    public record ImportResult(
            int totalRowsRead,
            int categoriesInserted,
            int suppliersInserted,
            int productsInserted,
            int salesInserted
    ) {}

    public boolean datasetFileExists() {
        File file = new File(datasetPath);
        return file.exists() && file.isFile();
    }

    public String getDatasetPath() {
        return datasetPath;
    }

    @Transactional
    public ImportResult importFromExcel(int actorUserId, String actorUsername) {
        File file = new File(datasetPath);
        if (!file.exists() || !file.isFile()) {
            throw new IllegalStateException("Dataset file not found at: " + file.getAbsolutePath());
        }

        List<ExcelRow> rows = parseExcelFile(file);
        if (rows.isEmpty()) {
            throw new IllegalStateException("Dataset file contains no data rows.");
        }

        // 1. Collect distinct categories and suppliers
        Set<String> categoryNames = new LinkedHashSet<>();
        Set<String> supplierNames = new LinkedHashSet<>();
        for (ExcelRow r : rows) {
            if (!r.category().isBlank()) {
                categoryNames.add(r.category());
            }
            if (!r.supplier().isBlank()) {
                supplierNames.add(r.supplier());
            }
        }

        // 2. Insert Categories (manual SQL)
        List<Object[]> catBatch = new ArrayList<>(categoryNames.size());
        for (String c : categoryNames) {
            catBatch.add(new Object[]{c, "Imported from supermarket dataset"});
        }
        int[] catCounts = jdbcTemplate.batchUpdate(
                "INSERT INTO categories (name, description) VALUES (?, ?) ON CONFLICT (name) DO NOTHING",
                catBatch
        );
        int categoriesInserted = countAffected(catCounts);

        // 3. Insert Suppliers (manual SQL)
        List<Object[]> supBatch = new ArrayList<>(supplierNames.size());
        for (String s : supplierNames) {
            supBatch.add(new Object[]{s, null, null, null, "Imported supplier"});
        }
        int[] supCounts = batchUpdateChunked(
                "INSERT INTO suppliers (name, contact_person, phone, email, address) VALUES (?, ?, ?, ?, ?) ON CONFLICT (name) DO NOTHING",
                supBatch,
                1000
        );
        int suppliersInserted = countAffected(supCounts);

        // 4. Load lookup maps via manual DQL
        Map<String, Integer> categoryIdMap = new HashMap<>();
        jdbcTemplate.query("SELECT category_id, name FROM categories", rs -> {
            categoryIdMap.put(rs.getString("name"), rs.getInt("category_id"));
        });

        Map<String, Integer> supplierIdMap = new HashMap<>();
        jdbcTemplate.query("SELECT supplier_id, name FROM suppliers", rs -> {
            supplierIdMap.put(rs.getString("name"), rs.getInt("supplier_id"));
        });

        // 5. Find existing SKUs so we only record stock movements / sales for newly inserted products
        Set<String> existingSkus = new HashSet<>();
        jdbcTemplate.query("SELECT sku FROM products", rs -> {
            existingSkus.add(rs.getString("sku"));
        });

        List<ExcelRow> newRows = new ArrayList<>();
        List<Object[]> prodBatch = new ArrayList<>();
        for (ExcelRow r : rows) {
            if (existingSkus.contains(r.productId())) {
                continue;
            }
            Integer catId = categoryIdMap.get(r.category());
            Integer supId = supplierIdMap.get(r.supplier());
            if (catId == null || supId == null) {
                continue;
            }
            newRows.add(r);
            prodBatch.add(new Object[]{
                    r.productId(),
                    r.productName(),
                    catId,
                    supId,
                    r.unitPrice(),
                    r.stockQuantity(),
                    r.reorderLevel(),
                    true
            });
        }

        int productsInserted = 0;
        if (!prodBatch.isEmpty()) {
            int[] prodCounts = batchUpdateChunked(
                    "INSERT INTO products (sku, name, category_id, supplier_id, unit_price, stock_quantity, min_stock_level, is_active) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT (sku) DO NOTHING",
                    prodBatch,
                    1000
            );
            productsInserted = countAffected(prodCounts);
        }

        // 6. Map SKU -> product_id for newly inserted rows
        Map<String, Integer> productIdMap = new HashMap<>();
        jdbcTemplate.query("SELECT product_id, sku FROM products", rs -> {
            productIdMap.put(rs.getString("sku"), rs.getInt("product_id"));
        });

        // 7. Insert Stock Movements (IN) for newly imported products
        List<Object[]> movBatch = new ArrayList<>();
        List<ExcelRow> soldRows = new ArrayList<>();
        for (ExcelRow r : newRows) {
            Integer pid = productIdMap.get(r.productId());
            if (pid == null) {
                continue;
            }
            if (r.stockQuantity() > 0) {
                LocalDateTime restockTs = (r.lastRestockDate() != null ? r.lastRestockDate() : LocalDate.now()).atTime(9, 0);
                movBatch.add(new Object[]{
                        pid,
                        actorUserId,
                        "IN",
                        r.stockQuantity(),
                        "Dataset restock (" + r.deliveryStatus() + ")",
                        Timestamp.valueOf(restockTs)
                });
            }
            if (r.unitsSold() > 0) {
                soldRows.add(r);
            }
        }

        if (!movBatch.isEmpty()) {
            batchUpdateChunked(
                    "INSERT INTO stock_movements (product_id, user_id, movement_type, quantity, note, created_at) " +
                    "VALUES (?, ?, ?, ?, ?, ?)",
                    movBatch,
                    1000
            );
        }

        // 8. Insert Historical Sales & Sale Items (manual SQL using PostgreSQL sequence allocation)
        int salesInserted = 0;
        if (!soldRows.isEmpty()) {
            List<Integer> saleIds = jdbcTemplate.queryForList(
                    "SELECT nextval(pg_get_serial_sequence('sales', 'sale_id'))::int FROM generate_series(1, ?)",
                    Integer.class,
                    soldRows.size()
            );

            List<Object[]> salesBatch = new ArrayList<>(soldRows.size());
            List<Object[]> saleItemsBatch = new ArrayList<>(soldRows.size());

            for (int i = 0; i < soldRows.size(); i++) {
                ExcelRow r = soldRows.get(i);
                Integer pid = productIdMap.get(r.productId());
                if (pid == null) {
                    continue;
                }
                int saleId = saleIds.get(i);
                LocalDateTime soldTs = (r.lastSoldDate() != null ? r.lastSoldDate() : LocalDate.now()).atTime(14, 30);
                BigDecimal subtotal = r.unitPrice().multiply(BigDecimal.valueOf(r.unitsSold())).setScale(2, RoundingMode.HALF_UP);

                salesBatch.add(new Object[]{
                        saleId,
                        actorUserId,
                        "Dataset Customer",
                        subtotal,
                        Timestamp.valueOf(soldTs)
                });
                saleItemsBatch.add(new Object[]{
                        saleId,
                        pid,
                        r.unitsSold(),
                        r.unitPrice(),
                        subtotal
                });
            }

            int[] saleCounts = batchUpdateChunked(
                    "INSERT INTO sales (sale_id, user_id, customer_name, total_amount, sale_date) VALUES (?, ?, ?, ?, ?)",
                    salesBatch,
                    1000
            );
            batchUpdateChunked(
                    "INSERT INTO sale_items (sale_id, product_id, quantity, unit_price, subtotal) VALUES (?, ?, ?, ?, ?)",
                    saleItemsBatch,
                    1000
            );
            salesInserted = countAffected(saleCounts);
        }

        auditService.logAs(
                actorUserId,
                actorUsername,
                "DATASET_IMPORTED",
                "DATASET",
                file.getName(),
                "Imported " + productsInserted + " products, " + categoriesInserted + " categories, " +
                suppliersInserted + " suppliers, " + salesInserted + " historical sales from " + file.getName()
        );

        return new ImportResult(rows.size(), categoriesInserted, suppliersInserted, productsInserted, salesInserted);
    }

    public List<ExcelRow> parseExcelFile(File file) {
        List<ExcelRow> result = new ArrayList<>();
        try (ZipFile zipFile = new ZipFile(file)) {
            List<String> sharedStrings = readSharedStrings(zipFile);
            ZipEntry sheetEntry = zipFile.getEntry("xl/worksheets/sheet1.xml");
            if (sheetEntry == null) {
                throw new IllegalStateException("xl/worksheets/sheet1.xml not found inside " + file.getName());
            }

            XMLInputFactory factory = XMLInputFactory.newInstance();
            factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
            factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);

            try (InputStream is = zipFile.getInputStream(sheetEntry)) {
                XMLStreamReader reader = factory.createXMLStreamReader(is);
                Map<Integer, String> currentRowCells = new HashMap<>();
                int currentColIndex = -1;
                String currentCellType = null;
                boolean insideRow = false;
                boolean insideValueOrText = false;
                StringBuilder cellText = new StringBuilder();
                boolean isHeader = true;

                while (reader.hasNext()) {
                    int event = reader.next();
                    if (event == XMLStreamConstants.START_ELEMENT) {
                        String name = reader.getLocalName();
                        if ("row".equals(name)) {
                            insideRow = true;
                            currentRowCells.clear();
                        } else if (insideRow && "c".equals(name)) {
                            String ref = reader.getAttributeValue(null, "r");
                            currentColIndex = ref != null ? columnRefToIndex(ref) : (currentColIndex + 1);
                            currentCellType = reader.getAttributeValue(null, "t");
                            cellText.setLength(0);
                        } else if (insideRow && ("v".equals(name) || "t".equals(name))) {
                            insideValueOrText = true;
                            cellText.setLength(0);
                        }
                    } else if (event == XMLStreamConstants.CHARACTERS || event == XMLStreamConstants.CDATA) {
                        if (insideValueOrText) {
                            cellText.append(reader.getText());
                        }
                    } else if (event == XMLStreamConstants.END_ELEMENT) {
                        String name = reader.getLocalName();
                        if (insideRow && ("v".equals(name) || "t".equals(name))) {
                            insideValueOrText = false;
                        } else if (insideRow && "c".equals(name)) {
                            String raw = cellText.toString().trim();
                            if ("s".equals(currentCellType) && !raw.isEmpty()) {
                                int idx = Integer.parseInt(raw);
                                raw = idx >= 0 && idx < sharedStrings.size() ? sharedStrings.get(idx) : raw;
                            }
                            currentRowCells.put(currentColIndex, raw);
                        } else if ("row".equals(name)) {
                            insideRow = false;
                            if (isHeader) {
                                isHeader = false;
                            } else if (!currentRowCells.isEmpty()) {
                                ExcelRow parsed = mapRow(currentRowCells);
                                if (parsed != null) {
                                    result.add(parsed);
                                }
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            throw new IllegalStateException("Failed to parse Excel dataset: " + e.getMessage(), e);
        }
        return result;
    }

    private List<String> readSharedStrings(ZipFile zipFile) throws Exception {
        ZipEntry entry = zipFile.getEntry("xl/sharedStrings.xml");
        if (entry == null) {
            return List.of();
        }
        List<String> strings = new ArrayList<>();
        XMLInputFactory factory = XMLInputFactory.newInstance();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);

        try (InputStream is = zipFile.getInputStream(entry)) {
            XMLStreamReader reader = factory.createXMLStreamReader(is);
            boolean insideSi = false;
            boolean insideT = false;
            StringBuilder sb = new StringBuilder();
            while (reader.hasNext()) {
                int ev = reader.next();
                if (ev == XMLStreamConstants.START_ELEMENT) {
                    String name = reader.getLocalName();
                    if ("si".equals(name)) {
                        insideSi = true;
                        sb.setLength(0);
                    } else if (insideSi && "t".equals(name)) {
                        insideT = true;
                    }
                } else if (ev == XMLStreamConstants.CHARACTERS || ev == XMLStreamConstants.CDATA) {
                    if (insideT) {
                        sb.append(reader.getText());
                    }
                } else if (ev == XMLStreamConstants.END_ELEMENT) {
                    String name = reader.getLocalName();
                    if ("t".equals(name)) {
                        insideT = false;
                    } else if ("si".equals(name)) {
                        insideSi = false;
                        strings.add(sb.toString());
                    }
                }
            }
        }
        return strings;
    }

    private ExcelRow mapRow(Map<Integer, String> cells) {
        String productId = cells.getOrDefault(1, "").trim();
        String productName = cells.getOrDefault(2, "").trim();
        String category = cells.getOrDefault(3, "").trim();
        String supplier = cells.getOrDefault(4, "").trim();
        if (productId.isEmpty() || productName.isEmpty()) {
            return null;
        }
        LocalDate snapshotDate = parseDate(cells.get(0));
        BigDecimal unitPrice = parseDecimal(cells.get(5));
        int stockQty = parseInt(cells.get(6));
        int reorderLevel = parseInt(cells.get(8));
        int unitsSold = parseInt(cells.get(10));
        BigDecimal salesValue = parseDecimal(cells.get(11));
        LocalDate lastSoldDate = parseDate(cells.get(12));
        LocalDate lastRestockDate = parseDate(cells.get(13));
        String deliveryStatus = cells.getOrDefault(16, "On Time").trim();

        return new ExcelRow(
                snapshotDate, productId, productName, category, supplier,
                unitPrice, stockQty, reorderLevel, unitsSold, salesValue,
                lastSoldDate, lastRestockDate, deliveryStatus
        );
    }

    private static int columnRefToIndex(String cellRef) {
        int col = 0;
        for (int i = 0; i < cellRef.length(); i++) {
            char ch = cellRef.charAt(i);
            if (Character.isLetter(ch)) {
                col = col * 26 + (Character.toUpperCase(ch) - 'A' + 1);
            } else {
                break;
            }
        }
        return col - 1;
    }

    private static BigDecimal parseDecimal(String val) {
        if (val == null || val.isBlank()) {
            return BigDecimal.ZERO;
        }
        return new BigDecimal(val.trim()).setScale(2, RoundingMode.HALF_UP);
    }

    private static int parseInt(String val) {
        if (val == null || val.isBlank()) {
            return 0;
        }
        return (int) Math.round(Double.parseDouble(val.trim()));
    }

    private static LocalDate parseDate(String val) {
        if (val == null || val.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(val.trim());
        } catch (Exception e) {
            return null;
        }
    }

    private int[] batchUpdateChunked(String sql, List<Object[]> args, int chunkSize) {
        int[] allCounts = new int[args.size()];
        int pos = 0;
        for (int start = 0; start < args.size(); start += chunkSize) {
            int end = Math.min(start + chunkSize, args.size());
            int[] chunkCounts = jdbcTemplate.batchUpdate(sql, args.subList(start, end));
            System.arraycopy(chunkCounts, 0, allCounts, pos, chunkCounts.length);
            pos += chunkCounts.length;
        }
        return allCounts;
    }

    private int countAffected(int[] counts) {
        int total = 0;
        for (int c : counts) {
            if (c > 0) {
                total += c;
            } else if (c == java.sql.Statement.SUCCESS_NO_INFO) {
                total += 1;
            }
        }
        return total;
    }
}
