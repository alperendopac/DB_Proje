package com.ceng454.market.controller;

import com.ceng454.market.model.DatabaseTableInfo;
import com.ceng454.market.model.PrivilegeMatrixView;
import com.ceng454.market.model.RoleInfo;
import com.ceng454.market.model.User;
import com.ceng454.market.repository.AccessControlRepository;
import com.ceng454.market.repository.ProductRepository;
import com.ceng454.market.repository.SystemSettingRepository;
import com.ceng454.market.repository.UserRepository;
import com.ceng454.market.security.CustomUserDetails;
import com.ceng454.market.security.LoginSuccessHandler;
import com.ceng454.market.security.PermissionService;
import com.ceng454.market.security.SecurityConfig;
import com.ceng454.market.service.AccessControlService;
import com.ceng454.market.service.AdminService;
import com.ceng454.market.service.EmployeeService;
import com.ceng454.market.service.ExcelDatasetImporter;
import com.ceng454.market.service.InventoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {AdminController.class, ProductController.class, EmployeeController.class, StockController.class, AuthController.class})
@Import({SecurityConfig.class, GlobalViewAttributes.class, PermissionService.class})
class SecurityRbacTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean private AdminService adminService;
    @MockitoBean private AccessControlService accessControlService;
    @MockitoBean private AccessControlRepository accessControlRepository;
    @MockitoBean private EmployeeService employeeService;
    @MockitoBean private ExcelDatasetImporter excelDatasetImporter;
    @MockitoBean private InventoryService inventoryService;
    @MockitoBean private SystemSettingRepository systemSettingRepository;
    @MockitoBean private ProductRepository productRepository;
    @MockitoBean private LoginSuccessHandler loginSuccessHandler;
    @MockitoBean private UserRepository userRepository;

    private CustomUserDetails buildPrincipal(int id, String username, String role) {
        User u = new User();
        u.setUserId(id);
        u.setUsername(username);
        u.setFullName(username + " User");
        u.setEmail(username + "@market.local");
        u.setPasswordHash("hashed");
        u.setRole(role);
        u.setActive(true);
        return new CustomUserDetails(u);
    }

    @BeforeEach
    void setupDefaults() {
        when(systemSettingRepository.findValueByKey("market_name")).thenReturn(Optional.of("Test Market"));
        when(systemSettingRepository.findValueByKey("currency_symbol")).thenReturn(Optional.of("$"));
        when(systemSettingRepository.findValueByKey("sales_enabled")).thenReturn(Optional.of("true"));
        when(adminService.getSetting("default_low_stock_threshold", "10")).thenReturn("10");
        when(productRepository.countLowStock()).thenReturn(0);
        when(accessControlRepository.findRoleByCode(anyString())).thenReturn(Optional.empty());
        when(accessControlRepository.findLiveManageableTableNames()).thenReturn(List.of("employees", "products"));
        when(accessControlRepository.findTablePrivilegesByRole(anyString())).thenReturn(Map.of());
        when(accessControlRepository.findSystemPrivilegesByRole(anyString())).thenReturn(Set.of());
    }

    @Test
    void unauthenticatedAccessRedirectsToLogin() throws Exception {
        mockMvc.perform(get("/admin/privileges"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    void employeeCanOnlyReadProductStocksAndCannotWriteOrViewEmployees() throws Exception {
        CustomUserDetails employee = buildPrincipal(4, "employee", "EMPLOYEE");

        when(accessControlRepository.hasTablePrivilege("EMPLOYEE", "products", "SELECT")).thenReturn(true);
        when(accessControlRepository.hasTablePrivilege("EMPLOYEE", "stock_movements", "SELECT")).thenReturn(true);
        when(inventoryService.countProducts(null, null, false)).thenReturn(0);
        when(inventoryService.searchProductsPaged(null, null, false, 0, 50)).thenReturn(List.of());
        when(inventoryService.getAllCategories()).thenReturn(List.of());
        when(inventoryService.findProductsForPicker(null, 100)).thenReturn(List.of());
        when(inventoryService.getRecentStockMovements(50)).thenReturn(List.of());

        // Allowed: check stocks
        mockMvc.perform(get("/products").with(user(employee)))
                .andExpect(status().isOk())
                .andExpect(view().name("products/list"));
        mockMvc.perform(get("/stock").with(user(employee)))
                .andExpect(status().isOk())
                .andExpect(view().name("stock/index"));

        // Forbidden: add/delete products, record stock, view employees, admin routes
        mockMvc.perform(get("/products/new").with(user(employee)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/products/1/delete").with(user(employee)).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/stock/record").with(user(employee)).with(csrf())
                        .param("productId", "1").param("movementType", "IN").param("quantity", "5"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/employees").with(user(employee)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/privileges").with(user(employee)))
                .andExpect(status().isForbidden());
    }

    @Test
    void sectionLeadCanAddAndRemoveProductsAndGainsEmployeeReadOnlyWhenGrantedByAdmin() throws Exception {
        CustomUserDetails lead = buildPrincipal(3, "lead", "SECTION_LEAD");

        when(accessControlRepository.hasTablePrivilege("SECTION_LEAD", "products", "SELECT")).thenReturn(true);
        when(accessControlRepository.hasTablePrivilege("SECTION_LEAD", "products", "INSERT")).thenReturn(true);
        when(accessControlRepository.hasTablePrivilege("SECTION_LEAD", "products", "DELETE")).thenReturn(true);
        when(inventoryService.getAllCategories()).thenReturn(List.of());
        when(inventoryService.searchSuppliersPaged(null, 0, 100)).thenReturn(List.of());

        // Allowed: add & delete products
        mockMvc.perform(get("/products/new").with(user(lead)))
                .andExpect(status().isOk())
                .andExpect(view().name("products/form"));
        mockMvc.perform(post("/products/1/delete").with(user(lead)).with(csrf()))
                .andExpect(status().is3xxRedirection());

        // Initially forbidden: employees table
        when(accessControlRepository.hasTablePrivilege("SECTION_LEAD", "employees", "SELECT")).thenReturn(false);
        mockMvc.perform(get("/employees").with(user(lead)))
                .andExpect(status().isForbidden());

        // Admin dynamically grants SELECT on employees to SECTION_LEAD
        when(accessControlRepository.hasTablePrivilege("SECTION_LEAD", "employees", "SELECT")).thenReturn(true);
        when(accessControlRepository.hasTablePrivilege("SECTION_LEAD", "employees", "INSERT")).thenReturn(false);
        when(employeeService.searchEmployees(null, null)).thenReturn(List.of());
        when(employeeService.getDistinctJobTitles()).thenReturn(List.of());
        when(employeeService.countAll()).thenReturn(0);
        when(employeeService.getTotalSalary()).thenReturn(BigDecimal.ZERO);
        when(employeeService.getAverageSalary()).thenReturn(BigDecimal.ZERO);
        when(employeeService.getAverageAge()).thenReturn(BigDecimal.ZERO);

        // Immediately allowed to READ employees, still forbidden to INSERT employees
        mockMvc.perform(get("/employees").with(user(lead)))
                .andExpect(status().isOk())
                .andExpect(view().name("employees/list"));
        mockMvc.perform(post("/employees/create").with(user(lead)).with(csrf())
                        .param("firstName", "John").param("lastName", "Smith").param("jobTitle", "Cashier")
                        .param("age", "25").param("salary", "3000"))
                .andExpect(status().isForbidden());
    }

    @Test
    void managerCanReadAndInsertEmployeesButCannotAccessAdminPages() throws Exception {
        CustomUserDetails manager = buildPrincipal(2, "manager", "MANAGER");

        when(accessControlRepository.hasTablePrivilege("MANAGER", "employees", "SELECT")).thenReturn(true);
        when(accessControlRepository.hasTablePrivilege("MANAGER", "employees", "INSERT")).thenReturn(true);
        when(employeeService.searchEmployees(null, null)).thenReturn(List.of());
        when(employeeService.getDistinctJobTitles()).thenReturn(List.of());
        when(employeeService.countAll()).thenReturn(0);
        when(employeeService.getTotalSalary()).thenReturn(BigDecimal.ZERO);
        when(employeeService.getAverageSalary()).thenReturn(BigDecimal.ZERO);
        when(employeeService.getAverageAge()).thenReturn(BigDecimal.ZERO);

        mockMvc.perform(get("/employees").with(user(manager)))
                .andExpect(status().isOk())
                .andExpect(view().name("employees/list"));
        mockMvc.perform(post("/employees/create").with(user(manager)).with(csrf())
                        .param("firstName", "Emma").param("lastName", "Parker").param("jobTitle", "Cashier")
                        .param("age", "26").param("salary", "3100"))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/admin/privileges").with(user(manager)))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanAccessUsersOperationsAuditLogsAndPrivilegesPage() throws Exception {
        CustomUserDetails admin = buildPrincipal(1, "admin", "ADMIN");
        RoleInfo adminRole = new RoleInfo();
        adminRole.setRoleCode("ADMIN");
        adminRole.setDisplayName("Admin");
        adminRole.setPgRoleName("role_admin");
        adminRole.setSystem(true);

        when(adminService.getAllUsers()).thenReturn(List.of(admin.getUser()));
        when(accessControlService.getAllRoles()).thenReturn(List.of(adminRole));
        DatabaseTableInfo empTable = new DatabaseTableInfo(
                "employees", "employee_id, first_name, last_name, job_title, age, salary, created_at", 10, "/employees", false);
        when(accessControlService.getAllLiveDatabaseTables()).thenReturn(List.of(empTable));
        when(accessControlService.getManageableDatabaseTables()).thenReturn(List.of(empTable));
        when(accessControlService.getPrivilegeMatrixView()).thenReturn(new PrivilegeMatrixView(Map.of(), Map.of()));
        when(accessControlService.getPgDataDictionaryGrants()).thenReturn(List.of());
        when(accessControlService.getPgRoleNames()).thenReturn(List.of("role_admin"));
        when(adminService.getAllSettings()).thenReturn(List.of());
        when(adminService.getDatabaseTableStats()).thenReturn(List.of());
        when(adminService.getPostgreSqlVersion()).thenReturn("PostgreSQL 19");
        when(adminService.getDatabaseSize()).thenReturn("8 MB");
        when(excelDatasetImporter.datasetFileExists()).thenReturn(true);
        when(excelDatasetImporter.getDatasetPath()).thenReturn("supermarket_inventory_data2.xlsx");
        when(adminService.searchAuditLogs(null, null, 100)).thenReturn(List.of());
        when(adminService.getAuditActionTypes()).thenReturn(List.of("LOGIN"));

        mockMvc.perform(get("/admin/privileges").with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/privileges"));

        mockMvc.perform(get("/admin/users").with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/users"));

        mockMvc.perform(get("/admin/operations").with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/operations"));

        mockMvc.perform(get("/admin/audit-logs").with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/audit-logs"));
    }
}
