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
 * demo users (ADMIN, MUDUR, REYON_SEFI, CALISAN), sample employees (calisanlar),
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
        ensureUser("mudur", "Ahmet Yılmaz (Müdür)", "mudur@market.local", "mudur123", "MUDUR");
        ensureUser("reyon", "Ayşe Kaya (Reyon Şefi)", "reyon@market.local", "reyon123", "REYON_SEFI");
        ensureUser("calisan", "Mehmet Demir (Çalışan)", "calisan@market.local", "calisan123", "CALISAN");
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
        insertSampleEmployee("Ahmet",   "Yılmaz",   "Mağaza Müdürü",          42, new BigDecimal("68500.00"));
        insertSampleEmployee("Ayşe",    "Kaya",     "Reyon Şefi (Süt & Kahvaltılık)", 34, new BigDecimal("44200.00"));
        insertSampleEmployee("Mustafa", "Çelik",    "Reyon Şefi (Manav & Gıda)",      36, new BigDecimal("43800.00"));
        insertSampleEmployee("Zeynep",  "Arslan",   "Reyon Şefi (İçecek & Atıştırmalık)", 31, new BigDecimal("42500.00"));
        insertSampleEmployee("Mehmet",  "Demir",    "Stok Kontrol Çalışanı",  26, new BigDecimal("31500.00"));
        insertSampleEmployee("Elif",    "Şahin",    "Kasiyer",                24, new BigDecimal("29800.00"));
        insertSampleEmployee("Burak",   "Yıldız",   "Depo Görevlisi",         29, new BigDecimal("33200.00"));
        insertSampleEmployee("Selin",   "Aydın",    "Kasiyer",                23, new BigDecimal("29500.00"));
        insertSampleEmployee("Emre",    "Öztürk",   "Şarküteri Görevlisi",    32, new BigDecimal("35400.00"));
        insertSampleEmployee("Fatma",   "Koç",      "Stok Kontrol Çalışanı",  27, new BigDecimal("31800.00"));
    }

    private void insertSampleEmployee(String isim, String soyisim, String gorev, int yas, BigDecimal maas) {
        Employee emp = new Employee();
        emp.setIsim(isim);
        emp.setSoyisim(soyisim);
        emp.setGorev(gorev);
        emp.setYas(yas);
        emp.setMaas(maas);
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
        sup1.setName("Anatolia Dairy Co.");
        sup1.setContactPerson("Mehmet Yilmaz");
        sup1.setPhone("+90 312 555 0101");
        sup1.setEmail("orders@anatoliadairy.example");
        sup1.setAddress("Ankara Industrial Zone, Block B");
        int sup1Id = supplierRepository.insert(sup1);

        Supplier sup2 = new Supplier();
        sup2.setName("Global Beverage Supply");
        sup2.setContactPerson("Ayse Demir");
        sup2.setPhone("+90 212 555 0202");
        sup2.setEmail("supply@globalbev.example");
        sup2.setAddress("Istanbul Logistics Park, No 14");
        int sup2Id = supplierRepository.insert(sup2);

        Supplier sup3 = new Supplier();
        sup3.setName("Golden Harvest Foods");
        sup3.setContactPerson("Can Kaya");
        sup3.setPhone("+90 232 555 0303");
        sup3.setEmail("sales@goldenharvest.example");
        sup3.setAddress("Izmir Trade Center, Unit 8");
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
