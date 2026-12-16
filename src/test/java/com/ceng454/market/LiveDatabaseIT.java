package com.ceng454.market;

import com.ceng454.market.model.Employee;
import com.ceng454.market.model.Product;
import com.ceng454.market.model.RoleTableGrant;
import com.ceng454.market.model.Sale;
import com.ceng454.market.model.StockMovement;
import com.ceng454.market.model.User;
import com.ceng454.market.repository.AccessControlRepository;
import com.ceng454.market.repository.EmployeeRepository;
import com.ceng454.market.repository.ProductRepository;
import com.ceng454.market.repository.SaleRepository;
import com.ceng454.market.repository.StockMovementRepository;
import com.ceng454.market.repository.UserRepository;
import com.ceng454.market.service.AccessControlService;
import com.ceng454.market.service.AdminService;
import com.ceng454.market.service.EmployeeService;
import com.ceng454.market.service.InventoryService;
import com.ceng454.market.service.SalesService;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end checks against the REAL PostgreSQL database (market_db).
 * Every test runs inside a transaction that is rolled back, so data is not changed.
 * Run with: mvn test -Dtest=LiveDatabaseIT
 */
@SpringBootTest
@Transactional
class LiveDatabaseIT {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private ProductRepository productRepository;
    @Autowired private SaleRepository saleRepository;
    @Autowired private StockMovementRepository stockMovementRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private InventoryService inventoryService;
    @Autowired private SalesService salesService;
    @Autowired private AdminService adminService;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private EmployeeService employeeService;
    @Autowired private AccessControlRepository accessControlRepository;
    @Autowired private AccessControlService accessControlService;

    private int adminId() {
        return userRepository.findByUsername("admin").map(User::getUserId).orElseThrow();
    }

    private Product productWithStock(int minStock) {
        return productRepository.searchPaged(null, null, false, 0, 200).stream()
                .filter(p -> p.isActive() && p.getStockQuantity() >= minStock)
                .findFirst().orElseThrow();
    }

    @Test
    void datasetIsLoaded() {
        assertEquals(10000, productRepository.countAll());
        assertEquals(9, jdbc.queryForObject("SELECT COUNT(*) FROM categories", Integer.class));
        assertEquals(1022, productRepository.countLowStock());
    }

    @Test
    void searchAndPaginationQueriesWork() {
        assertEquals(50, productRepository.searchPaged(null, null, false, 0, 50).size());
        assertTrue(productRepository.countSearch("Juice", null, false) > 0);
        assertFalse(inventoryService.searchSuppliersPaged("Group", 0, 20).isEmpty());
        assertFalse(productRepository.findActiveForPicker("bread", 10).isEmpty());
    }

    @Test
    void reportsReturnDataFromDataset() {
        List<Map<String, Object>> daily = salesService.getDailySalesSummary(14);
        assertEquals(14, daily.size(), "Daily summary must show the latest 14 sale days from 2024 data");
        assertEquals(10, salesService.getTopSellingProducts(10).size());
        assertEquals(9, salesService.getSalesByCategory().size());
        assertNotNull(adminService.getDatabaseSize());
        assertTrue(adminService.getPostgreSqlVersion().contains("PostgreSQL"));
    }

    @Test
    void recordSale_thenUpdate_thenDeleteRestoresStock() {
        Product p = productWithStock(5);
        int before = p.getStockQuantity();

        int saleId = salesService.recordSale(adminId(), "IT Customer", List.of(p.getProductId()), List.of(3));
        assertEquals(before - 3, productRepository.findById(p.getProductId()).orElseThrow().getStockQuantity());

        salesService.updateSaleCustomer(saleId, "Updated Customer");
        Sale updated = saleRepository.findByIdWithItems(saleId).orElseThrow();
        assertEquals("Updated Customer", updated.getCustomerName());
        assertEquals(1, updated.getItems().size());

        salesService.deleteSaleAndRestoreStock(saleId, adminId());
        assertTrue(saleRepository.findByIdWithItems(saleId).isEmpty());
        assertEquals(before, productRepository.findById(p.getProductId()).orElseThrow().getStockQuantity());
    }

    @Test
    void saleExceedingStockIsRejected() {
        Product p = productWithStock(1);
        assertThrows(IllegalStateException.class, () ->
                salesService.recordSale(adminId(), "X", List.of(p.getProductId()), List.of(p.getStockQuantity() + 1)));
    }

    @Test
    void stockMovement_insertUpdateDelete() {
        Product p = productWithStock(1);
        int before = p.getStockQuantity();

        inventoryService.recordStockEntry(p.getProductId(), adminId(), "IN", 10, "IT restock");
        StockMovement m = stockMovementRepository.findRecent(1).get(0);
        assertEquals(before + 10, productRepository.findById(p.getProductId()).orElseThrow().getStockQuantity());

        inventoryService.updateStockMovement(m.getMovementId(), 15, "IT restock fixed");
        assertEquals(before + 15, productRepository.findById(p.getProductId()).orElseThrow().getStockQuantity());
        assertEquals("IT restock fixed", stockMovementRepository.findById(m.getMovementId()).orElseThrow().getNote());

        inventoryService.deleteStockMovement(m.getMovementId());
        assertTrue(stockMovementRepository.findById(m.getMovementId()).isEmpty());
        assertEquals(before, productRepository.findById(p.getProductId()).orElseThrow().getStockQuantity());
    }

    @Test
    void adminUserManagementAndSettings() {
        int id = adminService.createUser("it_user", "IT User", "it@market.local", "secret123", "EMPLOYEE", true);
        adminService.updateUser(id, "IT User 2", "it2@market.local", "MANAGER", true, adminId());
        assertEquals("MANAGER", userRepository.findById(id).orElseThrow().getRole());
        adminService.toggleUserStatus(id, adminId());
        assertFalse(userRepository.findById(id).orElseThrow().isActive());
        adminService.deleteUser(id, adminId());
        assertTrue(userRepository.findById(id).isEmpty());

        adminService.updateSetting("sales_enabled", "false", adminId());
        assertFalse(salesService.isSalesEnabled());
        assertFalse(adminService.searchAuditLogs("USER_CREATED", null, 10).isEmpty());
    }

    @Test
    void employeesTableSeededAndCrudWorks() {
        assertTrue(employeeRepository.countAll() >= 10, "Seeded employees table should have sample employees");

        int newId = employeeService.createEmployee("Test", "Employee", "Cashier", 25, new BigDecimal("3200.00"));
        Employee created = employeeRepository.findById(newId).orElseThrow();
        assertEquals("Test", created.getFirstName());
        assertEquals("Employee", created.getLastName());
        assertEquals("Cashier", created.getJobTitle());
        assertEquals(25, created.getAge());

        employeeService.updateEmployee(newId, "Test", "Employee", "Section Lead", 26, new BigDecimal("4100.00"));
        assertEquals("Section Lead", employeeRepository.findById(newId).orElseThrow().getJobTitle());

        employeeService.deleteEmployee(newId);
        assertTrue(employeeRepository.findById(newId).isEmpty());
    }

    @Test
    void dynamicGrantAndRevokeSyncsWithLivePostgreSqlDataDictionary() {
        // Verify live PostgreSQL table discovery from information_schema.tables (not hardcoded)
        List<String> liveTables = accessControlRepository.findLiveManageableTableNames();
        assertTrue(liveTables.contains("employees"), "employees must exist in PostgreSQL information_schema.tables");
        assertTrue(liveTables.contains("products"), "products must exist in PostgreSQL information_schema.tables");
        assertTrue(accessControlService.getAllLiveDatabaseTables().stream()
                .anyMatch(t -> "employees".equals(t.getTableName())
                        && t.getColumnsSummary().contains("employee_id")
                        && t.getColumnsSummary().contains("salary")
                        && t.getRowCount() >= 10));

        // Default: SECTION_LEAD has no SELECT on employees
        assertFalse(accessControlRepository.hasTablePrivilege("SECTION_LEAD", "employees", "SELECT"));
        // Default: MANAGER has SELECT and INSERT on employees
        assertTrue(accessControlRepository.hasTablePrivilege("MANAGER", "employees", "SELECT"));
        assertTrue(accessControlRepository.hasTablePrivilege("MANAGER", "employees", "INSERT"));
        // Default: EMPLOYEE only has SELECT on products & stock_movements
        assertTrue(accessControlRepository.hasTablePrivilege("EMPLOYEE", "products", "SELECT"));
        assertFalse(accessControlRepository.hasTablePrivilege("EMPLOYEE", "products", "INSERT"));

        // Admin executes GRANT SELECT ON employees TO role_section_lead
        String grantSql = accessControlService.executeDcl("GRANT", "SELECT", "employees", "SECTION_LEAD", "admin");
        assertEquals("GRANT SELECT ON TABLE employees TO role_section_lead;", grantSql);
        assertTrue(accessControlRepository.hasTablePrivilege("SECTION_LEAD", "employees", "SELECT"));

        List<RoleTableGrant> pgGrants = accessControlRepository.findPgDataDictionaryGrants();
        assertTrue(pgGrants.stream().anyMatch(g ->
                "role_section_lead".equals(g.getGrantee())
                        && "employees".equals(g.getTableName())
                        && "SELECT".equals(g.getPrivilegeType())));

        // Admin executes REVOKE SELECT ON employees FROM role_section_lead
        String revokeSql = accessControlService.executeDcl("REVOKE", "SELECT", "employees", "SECTION_LEAD", "admin");
        assertEquals("REVOKE SELECT ON TABLE employees FROM role_section_lead;", revokeSql);
        assertFalse(accessControlRepository.hasTablePrivilege("SECTION_LEAD", "employees", "SELECT"));
    }
}
