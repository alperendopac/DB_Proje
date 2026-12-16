package com.ceng454.market.service;

import com.ceng454.market.model.Employee;
import com.ceng454.market.model.Product;
import com.ceng454.market.model.Supplier;
import com.ceng454.market.model.User;
import com.ceng454.market.repository.*;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Seeds default roles/privileges (with live PostgreSQL GRANT/REVOKE sync),
 * demo users (ADMIN, MANAGER, SECTION_LEAD, EMPLOYEE), sample employees (employees table),
 * system settings, categories, suppliers, and sample products using manual SQL.
 */
@Component
public class DataSeeder implements ApplicationRunner {

    private final UserRepository userRepository;
    private final EmployeeRepository employeeRepository;
    private final AccessControlService accessControlService;
    private final SystemSettingRepository systemSettingRepository;
    private final CategoryRepository categoryRepository;
    private final SupplierRepository supplierRepository;
    private final ProductRepository productRepository;
    private final StockMovementRepository stockMovementRepository;
    private final AuditLogRepository auditLogRepository;
    private final PasswordEncoder passwordEncoder;
    private final ExcelDatasetImporter excelDatasetImporter;

    public DataSeeder(UserRepository userRepository,
                      EmployeeRepository employeeRepository,
                      AccessControlService accessControlService,
                      SystemSettingRepository systemSettingRepository,
                      CategoryRepository categoryRepository,
                      SupplierRepository supplierRepository,
                      ProductRepository productRepository,
                      StockMovementRepository stockMovementRepository,
                      AuditLogRepository auditLogRepository,
                      PasswordEncoder passwordEncoder,
                      ExcelDatasetImporter excelDatasetImporter) {
        this.userRepository = userRepository;
        this.employeeRepository = employeeRepository;
        this.accessControlService = accessControlService;
        this.systemSettingRepository = systemSettingRepository;
        this.categoryRepository = categoryRepository;
        this.supplierRepository = supplierRepository;
        this.productRepository = productRepository;
        this.stockMovementRepository = stockMovementRepository;
        this.auditLogRepository = auditLogRepository;
        this.passwordEncoder = passwordEncoder;
        this.excelDatasetImporter = excelDatasetImporter;
    }

    @Override
    public void run(ApplicationArguments args) {
        accessControlService.seedDefaultPrivilegesAndSyncPg();
        int adminId = seedUsers();
        seedEmployees();
        seedSettings(adminId);
        if (productRepository.countAll() == 0 && excelDatasetImporter.datasetFileExists()) {
            excelDatasetImporter.importFromExcel(adminId, "admin");
        } else {
            seedCatalog(adminId);
        }
    }

    private int seedUsers() {
        int adminId = ensureUser("admin", "System Administrator", "admin@market.local", "admin123", "ADMIN");
        ensureUser("manager", "James Miller (Manager)", "manager@market.local", "manager123", "MANAGER");
        ensureUser("lead", "Sarah Collins (Section Lead)", "lead@market.local", "lead123", "SECTION_LEAD");
        ensureUser("employee", "David Brooks (Employee)", "employee@market.local", "employee123", "EMPLOYEE");
        return adminId;
    }

    private int ensureUser(String username, String fullName, String email, String rawPassword, String role) {
        return userRepository.findByUsername(username)
                .map(User::getUserId)
                .orElseGet(() -> {
                    User u = new User();
                    u.setUsername(username);
                    u.setFullName(fullName);
                    u.setEmail(email);
                    u.setPasswordHash(passwordEncoder.encode(rawPassword));
                    u.setRole(role);
                    u.setActive(true);
                    int id = userRepository.insert(u);
                    auditLogRepository.insert(id, username, "SYSTEM_BOOTSTRAP", "USER", String.valueOf(id),
                            "Seeded demo account '" + username + "' with role " + role);
                    return id;
                });
    }

    private void seedEmployees() {
        if (employeeRepository.countAll() > 0) {
            return;
        }
        insertSampleEmployee("James",   "Miller",   "Store Manager",           42, new BigDecimal("6850.00"));
        insertSampleEmployee("Sarah",   "Collins",  "Section Lead",            34, new BigDecimal("4420.00"));
        insertSampleEmployee("Michael", "Turner",   "Section Lead",            36, new BigDecimal("4380.00"));
        insertSampleEmployee("Rachel",  "Bennett",  "Section Lead",            31, new BigDecimal("4250.00"));
        insertSampleEmployee("David",   "Brooks",   "Inventory Control Clerk",               26, new BigDecimal("3150.00"));
        insertSampleEmployee("Emily",   "Carter",   "Cashier",                               24, new BigDecimal("2980.00"));
        insertSampleEmployee("Daniel",  "Hayes",    "Warehouse Associate",                   29, new BigDecimal("3320.00"));
        insertSampleEmployee("Olivia",  "Reed",     "Cashier",                               23, new BigDecimal("2950.00"));
        insertSampleEmployee("Lucas",   "Morgan",   "Deli Specialist",                       32, new BigDecimal("3540.00"));
        insertSampleEmployee("Hannah",  "Foster",   "Inventory Control Clerk",               27, new BigDecimal("3180.00"));
    }

    private void insertSampleEmployee(String firstName, String lastName, String jobTitle, int age, BigDecimal salary) {
        Employee emp = new Employee();
        emp.setFirstName(firstName);
        emp.setLastName(lastName);
        emp.setJobTitle(jobTitle);
        emp.setAge(age);
        emp.setSalary(salary);
        employeeRepository.insert(emp);
    }

    private void seedSettings(int adminId) {
        if (!systemSettingRepository.findAll().isEmpty()) {
            return;
        }
        systemSettingRepository.upsert("market_name", "CENG454 Fresh Market", "Display name of the market store", adminId);
        systemSettingRepository.upsert("currency_symbol", "$", "Currency symbol used across prices and reports", adminId);
        systemSettingRepository.upsert("default_low_stock_threshold", "10", "Default minimum stock level for low-stock alerts", adminId);
        systemSettingRepository.upsert("sales_enabled", "true", "Enable or pause POS sales operations (true/false)", adminId);
    }

    private void seedCatalog(int adminId) {
        if (categoryRepository.countAll() > 0 || supplierRepository.countAll() > 0 || productRepository.countAll() > 0) {
            return;
        }

        int dairyId = categoryRepository.insert("Dairy & Eggs", "Milk, cheese, yogurt, and fresh eggs");
        int beveragesId = categoryRepository.insert("Beverages", "Water, juices, tea, coffee, and soft drinks");
        int bakeryId = categoryRepository.insert("Bakery & Grains", "Bread, pasta, rice, and flour");
        int snacksId = categoryRepository.insert("Snacks", "Biscuits, chocolate, and nuts");

        Supplier sup1 = new Supplier();
        sup1.setName("Fresh Valley Dairy Co.");
        sup1.setContactPerson("Robert Hayes");
        sup1.setPhone("+1 312 555 0101");
        sup1.setEmail("orders@freshvalleydairy.example");
        sup1.setAddress("Chicago Industrial Park, Block B");
        int sup1Id = supplierRepository.insert(sup1);

        Supplier sup2 = new Supplier();
        sup2.setName("Global Beverage Supply");
        sup2.setContactPerson("Claire Dawson");
        sup2.setPhone("+1 212 555 0202");
        sup2.setEmail("supply@globalbev.example");
        sup2.setAddress("Newark Logistics Center, Unit 14");
        int sup2Id = supplierRepository.insert(sup2);

        Supplier sup3 = new Supplier();
        sup3.setName("Golden Harvest Foods");
        sup3.setContactPerson("Nathan Clark");
        sup3.setPhone("+1 415 555 0303");
        sup3.setEmail("sales@goldenharvest.example");
        sup3.setAddress("Oakland Trade Center, Unit 8");
        int sup3Id = supplierRepository.insert(sup3);

        insertSampleProduct("SKU-1001", "Whole Milk 1L", dairyId, sup1Id, new BigDecimal("2.40"), 45, 10, adminId);
        insertSampleProduct("SKU-1002", "Cheddar Cheese 400g", dairyId, sup1Id, new BigDecimal("5.80"), 7, 10, adminId);
        insertSampleProduct("SKU-2001", "Mineral Water 6-Pack", beveragesId, sup2Id, new BigDecimal("3.20"), 60, 15, adminId);
        insertSampleProduct("SKU-2002", "Roasted Coffee Beans 500g", beveragesId, sup2Id, new BigDecimal("11.50"), 5, 8, adminId);
        insertSampleProduct("SKU-3001", "Sourdough Bread", bakeryId, sup3Id, new BigDecimal("2.10"), 25, 10, adminId);
        insertSampleProduct("SKU-4001", "Dark Chocolate Bar 100g", snacksId, sup3Id, new BigDecimal("1.95"), 32, 12, adminId);
    }

    private void insertSampleProduct(String sku, String name, int categoryId, int supplierId,
                                     BigDecimal price, int stock, int minLevel, int adminId) {
        Product p = new Product();
        p.setSku(sku);
        p.setName(name);
        p.setCategoryId(categoryId);
        p.setSupplierId(supplierId);
        p.setUnitPrice(price);
        p.setStockQuantity(stock);
        p.setMinStockLevel(minLevel);
        p.setActive(true);
        int productId = productRepository.insert(p);
        stockMovementRepository.insert(productId, adminId, "IN", stock, "Initial seed inventory");
    }
}
