package com.ceng454.market.service;

import com.ceng454.market.model.Product;
import com.ceng454.market.model.User;
import com.ceng454.market.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CoreServicesTest {

    @Mock private UserRepository userRepository;
    @Mock private AccessControlRepository accessControlRepository;
    @Mock private SystemSettingRepository systemSettingRepository;
    @Mock private AuditLogRepository auditLogRepository;
    @Mock private SystemOperationsRepository systemOperationsRepository;
    @Mock private SaleRepository saleRepository;
    @Mock private ProductRepository productRepository;
    @Mock private StockMovementRepository stockMovementRepository;
    @Mock private AuditService auditService;

    private PasswordEncoder passwordEncoder;
    private AdminService adminService;
    private SalesService salesService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        adminService = new AdminService(
                userRepository,
                accessControlRepository,
                systemSettingRepository,
                auditLogRepository,
                systemOperationsRepository,
                passwordEncoder,
                auditService
        );
        salesService = new SalesService(
                saleRepository,
                productRepository,
                stockMovementRepository,
                systemSettingRepository,
                auditService
        );
    }

    @Test
    void createUser_hashesPasswordAndLogsAudit() {
        when(userRepository.findByUsername("cashier1")).thenReturn(Optional.empty());
        when(accessControlRepository.roleExists("EMPLOYEE")).thenReturn(true);
        when(userRepository.insert(any(User.class))).thenReturn(10);

        int id = adminService.createUser("cashier1", "Cashier One", "c1@market.local", "secret123", "EMPLOYEE", true);

        assertEquals(10, id);
        verify(userRepository).insert(argThat(u ->
                "cashier1".equals(u.getUsername())
                        && "EMPLOYEE".equals(u.getRole())
                        && passwordEncoder.matches("secret123", u.getPasswordHash())
        ));
        verify(auditService).log(eq("USER_CREATED"), eq("USER"), eq("10"), anyString());
    }

    @Test
    void adminCannotDeactivateOrDeleteSelfOrLastAdmin() {
        User admin = new User();
        admin.setUserId(1);
        admin.setUsername("admin");
        admin.setRole("ADMIN");
        admin.setActive(true);

        when(userRepository.findById(1)).thenReturn(Optional.of(admin));
        when(accessControlRepository.roleExists("EMPLOYEE")).thenReturn(true);

        assertThrows(IllegalStateException.class, () -> adminService.toggleUserStatus(1, 1));
        assertThrows(IllegalStateException.class, () -> adminService.deleteUser(1, 1));
        assertThrows(IllegalStateException.class, () ->
                adminService.updateUser(1, "Admin", "a@m.local", "EMPLOYEE", true, 1));

        User otherAdmin = new User();
        otherAdmin.setUserId(2);
        otherAdmin.setUsername("admin2");
        otherAdmin.setRole("ADMIN");
        otherAdmin.setActive(true);
        when(userRepository.findById(2)).thenReturn(Optional.of(otherAdmin));
        when(userRepository.countActiveAdmins()).thenReturn(1);

        assertThrows(IllegalStateException.class, () -> adminService.toggleUserStatus(2, 1));
    }

    @Test
    void recordSale_rejectsWhenSalesPausedByAdmin() {
        when(systemSettingRepository.findValueByKey("sales_enabled")).thenReturn(Optional.of("false"));

        IllegalStateException ex = assertThrows(IllegalStateException.class, () ->
                salesService.recordSale(1, "Walk-in", List.of(1), List.of(2)));
        assertTrue(ex.getMessage().contains("paused"));
        verifyNoInteractions(saleRepository);
    }

    @Test
    void recordSale_preventsSaleExceedingAvailableStock() {
        when(systemSettingRepository.findValueByKey("sales_enabled")).thenReturn(Optional.of("true"));

        Product milk = new Product();
        milk.setProductId(1);
        milk.setName("Whole Milk 1L");
        milk.setUnitPrice(new BigDecimal("2.50"));
        milk.setStockQuantity(3);
        milk.setActive(true);

        when(productRepository.findById(1)).thenReturn(Optional.of(milk));

        IllegalStateException ex = assertThrows(IllegalStateException.class, () ->
                salesService.recordSale(2, "John", List.of(1), List.of(5)));
        assertTrue(ex.getMessage().contains("Insufficient stock"));
        verify(saleRepository, never()).insertSale(anyInt(), anyString(), any());
    }

    @Test
    void recordSale_deductsStockAndCreatesSaleAndMovements() {
        when(systemSettingRepository.findValueByKey("sales_enabled")).thenReturn(Optional.of("true"));

        Product milk = new Product();
        milk.setProductId(1);
        milk.setName("Whole Milk 1L");
        milk.setUnitPrice(new BigDecimal("2.50"));
        milk.setStockQuantity(10);
        milk.setActive(true);

        when(productRepository.findById(1)).thenReturn(Optional.of(milk));
        when(saleRepository.insertSale(2, "John", new BigDecimal("7.50"))).thenReturn(99);
        when(productRepository.deductStockIfSufficient(1, 3)).thenReturn(true);

        int saleId = salesService.recordSale(2, "John", List.of(1), List.of(3));

        assertEquals(99, saleId);
        verify(saleRepository).insertSaleItem(99, 1, 3, new BigDecimal("2.50"), new BigDecimal("7.50"));
        verify(stockMovementRepository).insert(1, 2, "OUT", 3, "Sale #99");
        verify(auditService).log(eq("SALE_RECORDED"), eq("SALE"), eq("99"), anyString());
    }

    @Test
    void deleteSale_restoresStockAndDeletesSale() {
        com.ceng454.market.model.Sale sale = new com.ceng454.market.model.Sale();
        sale.setSaleId(55);
        sale.setTotalAmount(new BigDecimal("10.00"));
        com.ceng454.market.model.SaleItem item = new com.ceng454.market.model.SaleItem();
        item.setProductId(7);
        item.setQuantity(4);
        sale.setItems(List.of(item));

        when(saleRepository.findByIdWithItems(55)).thenReturn(Optional.of(sale));

        salesService.deleteSaleAndRestoreStock(55, 1);

        verify(productRepository).addStock(7, 4);
        verify(stockMovementRepository).insert(7, 1, "IN", 4, "Restored from deleted Sale #55");
        verify(saleRepository).deleteSaleById(55);
        verify(auditService).log(eq("SALE_DELETED"), eq("SALE"), eq("55"), anyString());
    }
}
