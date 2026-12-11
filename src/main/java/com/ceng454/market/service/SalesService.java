package com.ceng454.market.service;

import com.ceng454.market.model.Product;
import com.ceng454.market.model.Sale;
import com.ceng454.market.repository.ProductRepository;
import com.ceng454.market.repository.SaleRepository;
import com.ceng454.market.repository.StockMovementRepository;
import com.ceng454.market.repository.SystemSettingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class SalesService {

    private final SaleRepository saleRepository;
    private final ProductRepository productRepository;
    private final StockMovementRepository stockMovementRepository;
    private final SystemSettingRepository systemSettingRepository;
    private final AuditService auditService;

    public SalesService(SaleRepository saleRepository,
                        ProductRepository productRepository,
                        StockMovementRepository stockMovementRepository,
                        SystemSettingRepository systemSettingRepository,
                        AuditService auditService) {
        this.saleRepository = saleRepository;
        this.productRepository = productRepository;
        this.stockMovementRepository = stockMovementRepository;
        this.systemSettingRepository = systemSettingRepository;
        this.auditService = auditService;
    }

    public boolean isSalesEnabled() {
        return systemSettingRepository.findValueByKey("sales_enabled")
                .map(val -> !"false".equalsIgnoreCase(val.trim()))
                .orElse(true);
    }

    @Transactional
    public int recordSale(int userId, String customerName, List<Integer> productIds, List<Integer> quantities) {
        if (!isSalesEnabled()) {
            throw new IllegalStateException("Sales are currently paused by System Administrator (maintenance mode).");
        }
        if (productIds == null || quantities == null || productIds.isEmpty() || productIds.size() != quantities.size()) {
            throw new IllegalArgumentException("At least one valid product and quantity must be selected.");
        }

        BigDecimal totalAmount = BigDecimal.ZERO;
        // First pass: validate stock and compute total
        for (int i = 0; i < productIds.size(); i++) {
            Integer productId = productIds.get(i);
            Integer qty = quantities.get(i);
            if (productId == null || qty == null || qty <= 0) {
                throw new IllegalArgumentException("Each sale item must have a positive quantity.");
            }
            Product product = productRepository.findById(productId)
                    .orElseThrow(() -> new IllegalArgumentException("Product ID " + productId + " not found."));
            if (!product.isActive()) {
                throw new IllegalStateException("Product '" + product.getName() + "' is inactive and cannot be sold.");
            }
            if (product.getStockQuantity() < qty) {
                throw new IllegalStateException("Insufficient stock for '" + product.getName() +
                        "'. Requested: " + qty + ", Available: " + product.getStockQuantity());
            }
            BigDecimal lineSubtotal = product.getUnitPrice().multiply(BigDecimal.valueOf(qty));
            totalAmount = totalAmount.add(lineSubtotal);
        }

        String safeCustomer = (customerName != null && !customerName.isBlank())
                ? customerName.trim()
                : "Walk-in Customer";

        int saleId = saleRepository.insertSale(userId, safeCustomer, totalAmount);

        // Second pass: deduct stock atomically, write sale items & stock movements
        for (int i = 0; i < productIds.size(); i++) {
            int productId = productIds.get(i);
            int qty = quantities.get(i);
            Product product = productRepository.findById(productId)
                    .orElseThrow(() -> new IllegalArgumentException("Product ID " + productId + " not found."));

            boolean deducted = productRepository.deductStockIfSufficient(productId, qty);
            if (!deducted) {
                throw new IllegalStateException("Insufficient stock for '" + product.getName() + "' during checkout.");
            }

            BigDecimal subtotal = product.getUnitPrice().multiply(BigDecimal.valueOf(qty));
            saleRepository.insertSaleItem(saleId, productId, qty, product.getUnitPrice(), subtotal);
            stockMovementRepository.insert(productId, userId, "OUT", qty, "Sale #" + saleId);
        }

        auditService.log("SALE_RECORDED", "SALE", String.valueOf(saleId),
                "Recorded sale #" + saleId + " for " + safeCustomer + " total=" + totalAmount);
        return saleId;
    }

    public List<Sale> getRecentSales(int limit) {
        return saleRepository.findRecentSales(limit);
    }

    public Optional<Sale> getSaleDetails(int saleId) {
        return saleRepository.findByIdWithItems(saleId);
    }

    @Transactional
    public void updateSaleCustomer(int saleId, String customerName) {
        saleRepository.findByIdWithItems(saleId)
                .orElseThrow(() -> new IllegalArgumentException("Sale #" + saleId + " not found."));
        String safeCustomer = (customerName != null && !customerName.isBlank())
                ? customerName.trim()
                : "Walk-in Customer";
        saleRepository.updateCustomerName(saleId, safeCustomer);
        auditService.log("SALE_UPDATED", "SALE", String.valueOf(saleId),
                "Updated customer name on sale #" + saleId + " to '" + safeCustomer + "'");
    }

    @Transactional
    public void deleteSaleAndRestoreStock(int saleId, int actorUserId) {
        Sale sale = saleRepository.findByIdWithItems(saleId)
                .orElseThrow(() -> new IllegalArgumentException("Sale #" + saleId + " not found."));

        for (var item : sale.getItems()) {
            productRepository.addStock(item.getProductId(), item.getQuantity());
            stockMovementRepository.insert(item.getProductId(), actorUserId, "IN", item.getQuantity(),
                    "Restored from deleted Sale #" + saleId);
        }
        saleRepository.deleteSaleById(saleId);
        auditService.log("SALE_DELETED", "SALE", String.valueOf(saleId),
                "Deleted sale #" + saleId + " (total=" + sale.getTotalAmount() + ") and restored item stock");
    }

    public List<Map<String, Object>> getTopSellingProducts(int limit) {
        return saleRepository.findTopSellingProducts(limit);
    }

    public List<Map<String, Object>> getDailySalesSummary(int days) {
        return saleRepository.findDailySalesSummary(days);
    }

    public List<Map<String, Object>> getSalesByCategory() {
        return saleRepository.findSalesByCategory();
    }
}
