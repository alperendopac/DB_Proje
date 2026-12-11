package com.ceng454.market.controller;

import com.ceng454.market.model.*;
import com.ceng454.market.repository.*;
import com.ceng454.market.security.CustomUserDetails;
import com.ceng454.market.security.LoginSuccessHandler;
import com.ceng454.market.security.PermissionService;
import com.ceng454.market.security.SecurityConfig;
import com.ceng454.market.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest
@Import({SecurityConfig.class, GlobalViewAttributes.class, PermissionService.class})
class MvcTemplateRenderingTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean private AdminService adminService;
    @MockitoBean private AccessControlService accessControlService;
    @MockitoBean private AccessControlRepository accessControlRepository;
    @MockitoBean private EmployeeService employeeService;
    @MockitoBean private EmployeeRepository employeeRepository;
    @MockitoBean private ExcelDatasetImporter excelDatasetImporter;
    @MockitoBean private InventoryService inventoryService;
    @MockitoBean private SalesService salesService;
    @MockitoBean private SystemSettingRepository systemSettingRepository;
    @MockitoBean private ProductRepository productRepository;
    @MockitoBean private CategoryRepository categoryRepository;
    @MockitoBean private SupplierRepository supplierRepository;
    @MockitoBean private SaleRepository saleRepository;
    @MockitoBean private UserRepository userRepository;
    @MockitoBean private LoginSuccessHandler loginSuccessHandler;

    private CustomUserDetails adminPrincipal;

    @BeforeEach
    void setup() {
        User admin = new User();
        admin.setUserId(1);
        admin.setUsername("admin");
        admin.setFullName("System Admin");
        admin.setEmail("admin@market.local");
        admin.setPasswordHash("hash");
        admin.setRole("ADMIN");
        admin.setActive(true);
        admin.setLastLoginAt(LocalDateTime.now());
        adminPrincipal = new CustomUserDetails(admin);

        when(systemSettingRepository.findValueByKey("market_name")).thenReturn(Optional.of("Fresh Market"));
        when(systemSettingRepository.findValueByKey("currency_symbol")).thenReturn(Optional.of("$"));
        when(systemSettingRepository.findValueByKey("sales_enabled")).thenReturn(Optional.of("true"));
        when(adminService.getSetting("default_low_stock_threshold", "10")).thenReturn("10");
        when(productRepository.countLowStock()).thenReturn(1);
        when(productRepository.calculateTotalInventoryValue()).thenReturn(new BigDecimal("120.50"));
        when(saleRepository.calculateTodaySalesRevenue()).thenReturn(new BigDecimal("25.00"));
        when(saleRepository.calculateTotalSalesRevenue()).thenReturn(new BigDecimal("250.00"));
        when(saleRepository.countTotalSales()).thenReturn(5);
        when(employeeRepository.countAll()).thenReturn(10);
        when(accessControlRepository.findRoleByCode(anyString())).thenReturn(Optional.empty());
    }

    @Test
    void allMainEmployeeAndAdminTemplatesRenderWithoutErrors() throws Exception {
        Product p = new Product();
        p.setProductId(1);
        p.setSku("SKU-1");
        p.setName("Milk");
        p.setCategoryId(1);
        p.setCategoryName("Dairy");
        p.setSupplierId(1);
        p.setSupplierName("Anatolia");
        p.setUnitPrice(new BigDecimal("2.50"));
        p.setStockQuantity(5);
        p.setMinStockLevel(10);
        p.setActive(true);

        Employee emp = new Employee();
        emp.setCalisanId(1);
        emp.setIsim("Ahmet");
        emp.setSoyisim("Yılmaz");
        emp.setGorev("Mağaza Müdürü");
        emp.setYas(42);
        emp.setMaas(new BigDecimal("68500.00"));

        RoleInfo reyonRole = new RoleInfo();
        reyonRole.setRoleCode("REYON_SEFI");
        reyonRole.setDisplayName("Reyon Şefi");
        reyonRole.setPgRoleName("role_reyon_sefi");
        reyonRole.setSystem(true);

        when(productRepository.findLowStockProducts()).thenReturn(List.of(p));
        when(saleRepository.findRecentSales(5)).thenReturn(List.of());
        when(inventoryService.searchProducts(null, null, false)).thenReturn(List.of(p));
        when(inventoryService.countProducts(null, null, false)).thenReturn(1);
        when(inventoryService.searchProductsPaged(null, null, false, 0, 50)).thenReturn(List.of(p));
        when(inventoryService.getAllCategories()).thenReturn(List.of());
        when(inventoryService.getAllSuppliers()).thenReturn(List.of());
        when(inventoryService.countSuppliers(null)).thenReturn(0);
        when(inventoryService.searchSuppliersPaged(null, 0, 50)).thenReturn(List.of());
        when(inventoryService.findProductsForPicker(null, 100)).thenReturn(List.of(p));
        when(inventoryService.getAllActiveProducts()).thenReturn(List.of(p));
        when(inventoryService.getLowStockProducts()).thenReturn(List.of(p));
        when(inventoryService.getRecentStockMovements(50)).thenReturn(List.of());
        when(salesService.getRecentSales(30)).thenReturn(List.of());
        when(employeeService.searchEmployees(null, null)).thenReturn(List.of(emp));
        when(employeeService.getDistinctGorevler()).thenReturn(List.of("Mağaza Müdürü"));
        when(employeeService.countAll()).thenReturn(1);
        when(employeeService.getTotalSalary()).thenReturn(new BigDecimal("68500.00"));
        when(employeeService.getAverageSalary()).thenReturn(new BigDecimal("68500.00"));
        when(employeeService.getAverageAge()).thenReturn(new BigDecimal("42.0"));
        when(adminService.getAllUsers()).thenReturn(List.of(adminPrincipal.getUser()));
        when(adminService.getUserById(1)).thenReturn(Optional.of(adminPrincipal.getUser()));
        when(accessControlService.getAllRoles()).thenReturn(List.of(reyonRole));
        DatabaseTableInfo productsTbl = new DatabaseTableInfo(
                "products", "product_id, sku, name, stock_quantity", 1, "/products", false);
        DatabaseTableInfo calisanlarTbl = new DatabaseTableInfo(
                "calisanlar", "calisan_id, isim, soyisim, gorev, yas, maas", 1, "/employees", false);
        when(accessControlService.getAllLiveDatabaseTables()).thenReturn(List.of(calisanlarTbl, productsTbl));
        when(accessControlService.getManageableDatabaseTables()).thenReturn(List.of(calisanlarTbl, productsTbl));
        when(accessControlService.getPrivilegeMatrixView()).thenReturn(new PrivilegeMatrixView(
                Map.of("REYON_SEFI", Map.of("products", Set.of("SELECT", "INSERT"))),
                Map.of("REYON_SEFI", Set.of("CREATE_SESSION", "VIEW_DASHBOARD", "VIEW_REPORTS"))
        ));
        when(accessControlRepository.findLiveManageableTableNames()).thenReturn(List.of("calisanlar", "products"));
        when(accessControlService.getPgDataDictionaryGrants()).thenReturn(List.of(
                new RoleTableGrant("role_reyon_sefi", "public", "products", "SELECT", "NO")
        ));
        when(accessControlService.getPgRoleNames()).thenReturn(List.of("role_reyon_sefi"));
        when(adminService.getAllSettings()).thenReturn(List.of());
        when(adminService.getDatabaseTableStats()).thenReturn(List.of(new TableStat("users", 4)));
        when(adminService.getPostgreSqlVersion()).thenReturn("PostgreSQL 19");
        when(adminService.getDatabaseSize()).thenReturn("8 MB");
        when(excelDatasetImporter.datasetFileExists()).thenReturn(true);
        when(excelDatasetImporter.getDatasetPath()).thenReturn("supermarket_inventory_data2.xlsx");
        when(adminService.searchAuditLogs(null, null, 100)).thenReturn(List.of());
        when(adminService.getAuditActionTypes()).thenReturn(List.of("LOGIN"));

        mockMvc.perform(get("/login")).andExpect(status().isOk());
        mockMvc.perform(get("/access-denied").with(user(adminPrincipal))).andExpect(status().isOk());
        mockMvc.perform(get("/").with(user(adminPrincipal))).andExpect(status().isOk());
        mockMvc.perform(get("/products").with(user(adminPrincipal))).andExpect(status().isOk());
        mockMvc.perform(get("/products/new").with(user(adminPrincipal))).andExpect(status().isOk());
        mockMvc.perform(get("/categories").with(user(adminPrincipal))).andExpect(status().isOk());
        mockMvc.perform(get("/suppliers").with(user(adminPrincipal))).andExpect(status().isOk());
        mockMvc.perform(get("/stock").with(user(adminPrincipal))).andExpect(status().isOk());
        mockMvc.perform(get("/sales").with(user(adminPrincipal))).andExpect(status().isOk());
        mockMvc.perform(get("/reports").with(user(adminPrincipal))).andExpect(status().isOk());
        mockMvc.perform(get("/employees").with(user(adminPrincipal))).andExpect(status().isOk());
        mockMvc.perform(get("/admin/privileges").with(user(adminPrincipal))).andExpect(status().isOk());
        mockMvc.perform(get("/admin/users").with(user(adminPrincipal))).andExpect(status().isOk());
        mockMvc.perform(get("/admin/users/1/edit").with(user(adminPrincipal))).andExpect(status().isOk());
        mockMvc.perform(get("/admin/operations").with(user(adminPrincipal))).andExpect(status().isOk());
        mockMvc.perform(get("/admin/audit-logs").with(user(adminPrincipal))).andExpect(status().isOk());
    }
}
