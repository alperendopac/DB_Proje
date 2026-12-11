package com.ceng454.market.service;

import com.ceng454.market.model.*;
import com.ceng454.market.repository.CategoryRepository;
import com.ceng454.market.repository.ProductRepository;
import com.ceng454.market.repository.StockMovementRepository;
import com.ceng454.market.repository.SupplierRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Service
public class InventoryService {

    private final CategoryRepository categoryRepository;
    private final SupplierRepository supplierRepository;
    private final ProductRepository productRepository;
    private final StockMovementRepository stockMovementRepository;
    private final AuditService auditService;

    public InventoryService(CategoryRepository categoryRepository,
                            SupplierRepository supplierRepository,
                            ProductRepository productRepository,
                            StockMovementRepository stockMovementRepository,
                            AuditService auditService) {
        this.categoryRepository = categoryRepository;
        this.supplierRepository = supplierRepository;
        this.productRepository = productRepository;
        this.stockMovementRepository = stockMovementRepository;
        this.auditService = auditService;
    }

    public List<Category> getAllCategories() {
        return categoryRepository.findAllWithProductCount();
    }

    public Optional<Category> getCategoryById(int id) {
        return categoryRepository.findById(id);
    }

    @Transactional
    public int createCategory(String name, String description) {
        int id = categoryRepository.insert(name.trim(), description != null ? description.trim() : null);
        auditService.log("CATEGORY_CREATED", "CATEGORY", String.valueOf(id), "Created category: " + name);
        return id;
    }

    @Transactional
    public void updateCategory(int id, String name, String description) {
        categoryRepository.update(id, name.trim(), description != null ? description.trim() : null);
        auditService.log("CATEGORY_UPDATED", "CATEGORY", String.valueOf(id), "Updated category: " + name);
    }

    @Transactional
    public void deleteCategory(int id) {
        Category cat = categoryRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Category not found."));
        if (cat.getProductCount() > 0) {
            throw new IllegalStateException("Cannot delete category '" + cat.getName() + "' because it has linked products.");
        }
        categoryRepository.deleteById(id);
        auditService.log("CATEGORY_DELETED", "CATEGORY", String.valueOf(id), "Deleted category: " + cat.getName());
    }

    public List<Supplier> getAllSuppliers() {
        return supplierRepository.findAllWithProductCount();
    }

    public List<Supplier> searchSuppliersPaged(String keyword, int page, int size) {
        return supplierRepository.searchPagedWithProductCount(keyword, page, size);
    }

    public int countSuppliers(String keyword) {
        return supplierRepository.countSearch(keyword);
    }

    public Optional<Supplier> getSupplierById(int id) {
        return supplierRepository.findById(id);
    }

    @Transactional
    public int createSupplier(Supplier supplier) {
        int id = supplierRepository.insert(supplier);
        auditService.log("SUPPLIER_CREATED", "SUPPLIER", String.valueOf(id), "Created supplier: " + supplier.getName());
        return id;
    }

    @Transactional
    public void updateSupplier(Supplier supplier) {
        supplierRepository.update(supplier);
        auditService.log("SUPPLIER_UPDATED", "SUPPLIER", String.valueOf(supplier.getSupplierId()),
                "Updated supplier: " + supplier.getName());
    }

    @Transactional
    public void deleteSupplier(int id) {
        Supplier sup = supplierRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Supplier not found."));
        if (sup.getProductCount() > 0) {
            throw new IllegalStateException("Cannot delete supplier '" + sup.getName() + "' because it has linked products.");
        }
        supplierRepository.deleteById(id);
        auditService.log("SUPPLIER_DELETED", "SUPPLIER", String.valueOf(id), "Deleted supplier: " + sup.getName());
    }

    public List<Product> searchProducts(String keyword, Integer categoryId, boolean lowStockOnly) {
        return productRepository.search(keyword, categoryId, lowStockOnly);
    }

    public List<Product> searchProductsPaged(String keyword, Integer categoryId, boolean lowStockOnly, int page, int size) {
        return productRepository.searchPaged(keyword, categoryId, lowStockOnly, page, size);
    }

    public int countProducts(String keyword, Integer categoryId, boolean lowStockOnly) {
        return productRepository.countSearch(keyword, categoryId, lowStockOnly);
    }

    public List<Product> findProductsForPicker(String keyword, int limit) {
        return productRepository.findActiveForPicker(keyword, limit);
    }

    public List<Product> getAllActiveProducts() {
        return productRepository.findAllActive();
    }

    public List<Product> getLowStockProducts() {
        return productRepository.findLowStockProducts();
    }

    public Optional<Product> getProductById(int id) {
        return productRepository.findById(id);
    }

    @Transactional
    public int createProduct(Product product, int userId) {
        if (product.getUnitPrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Unit price cannot be negative.");
        }
        if (product.getStockQuantity() < 0 || product.getMinStockLevel() < 0) {
            throw new IllegalArgumentException("Stock quantities cannot be negative.");
        }
        int id = productRepository.insert(product);
        if (product.getStockQuantity() > 0) {
            stockMovementRepository.insert(id, userId, "IN", product.getStockQuantity(), "Initial opening stock");
        }
        auditService.log("PRODUCT_CREATED", "PRODUCT", String.valueOf(id),
                "Created product " + product.getSku() + " (" + product.getName() + ")");
        return id;
    }

    @Transactional
    public void updateProduct(Product product) {
        if (product.getUnitPrice().compareTo(BigDecimal.ZERO) < 0 || product.getMinStockLevel() < 0) {
            throw new IllegalArgumentException("Price and minimum stock level must be non-negative.");
        }
        productRepository.update(product);
        auditService.log("PRODUCT_UPDATED", "PRODUCT", String.valueOf(product.getProductId()),
                "Updated product " + product.getSku() + " (" + product.getName() + ")");
    }

    @Transactional
    public void deleteProduct(int id) {
        Product p = productRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Product not found."));
        productRepository.deleteById(id);
        auditService.log("PRODUCT_DELETED", "PRODUCT", String.valueOf(id),
                "Deleted product " + p.getSku() + " (" + p.getName() + ")");
    }

    @Transactional
    public void recordStockEntry(int productId, int userId, String movementType, int quantity, String note) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be greater than zero.");
        }
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new IllegalArgumentException("Product not found."));

        switch (movementType) {
            case "IN" -> productRepository.addStock(productId, quantity);
            case "OUT" -> {
                boolean ok = productRepository.deductStockIfSufficient(productId, quantity);
                if (!ok) {
                    throw new IllegalStateException("Insufficient stock for '" + product.getName() +
                            "'. Available: " + product.getStockQuantity());
                }
            }
            case "ADJUSTMENT" -> productRepository.setExactStock(productId, quantity);
            default -> throw new IllegalArgumentException("Invalid movement type: " + movementType);
        }

        stockMovementRepository.insert(productId, userId, movementType, quantity,
                note != null && !note.isBlank() ? note.trim() : "Manual stock " + movementType);
        auditService.log("STOCK_" + movementType, "PRODUCT", String.valueOf(productId),
                "Stock " + movementType + " (" + quantity + ") for " + product.getName());
    }

    public List<StockMovement> getRecentStockMovements(int limit) {
        return stockMovementRepository.findRecent(limit);
    }

    @Transactional
    public void updateStockMovement(int movementId, int newQuantity, String note) {
        if (newQuantity <= 0) {
            throw new IllegalArgumentException("Quantity must be greater than zero.");
        }
        StockMovement existing = stockMovementRepository.findById(movementId)
                .orElseThrow(() -> new IllegalArgumentException("Stock movement not found."));
        int delta = newQuantity - existing.getQuantity();

        if ("IN".equals(existing.getMovementType())) {
            if (delta > 0) {
                productRepository.addStock(existing.getProductId(), delta);
            } else if (delta < 0) {
                boolean ok = productRepository.deductStockIfSufficient(existing.getProductId(), -delta);
                if (!ok) {
                    throw new IllegalStateException("Cannot reduce IN quantity because stock has already been used.");
                }
            }
        } else if ("OUT".equals(existing.getMovementType())) {
            if (delta > 0) {
                boolean ok = productRepository.deductStockIfSufficient(existing.getProductId(), delta);
                if (!ok) {
                    throw new IllegalStateException("Insufficient stock to increase OUT quantity.");
                }
            } else if (delta < 0) {
                productRepository.addStock(existing.getProductId(), -delta);
            }
        } else if ("ADJUSTMENT".equals(existing.getMovementType())) {
            productRepository.setExactStock(existing.getProductId(), newQuantity);
        }

        String safeNote = (note != null && !note.isBlank()) ? note.trim() : existing.getNote();
        stockMovementRepository.update(movementId, newQuantity, safeNote);
        auditService.log("STOCK_MOVEMENT_UPDATED", "STOCK_MOVEMENT", String.valueOf(movementId),
                "Updated movement #" + movementId + " (" + existing.getMovementType() + ") qty " +
                existing.getQuantity() + " -> " + newQuantity);
    }

    @Transactional
    public void deleteStockMovement(int movementId) {
        StockMovement existing = stockMovementRepository.findById(movementId)
                .orElseThrow(() -> new IllegalArgumentException("Stock movement not found."));

        if ("IN".equals(existing.getMovementType())) {
            boolean ok = productRepository.deductStockIfSufficient(existing.getProductId(), existing.getQuantity());
            if (!ok) {
                throw new IllegalStateException("Cannot delete IN movement #" + movementId +
                        " because the stock has already been consumed.");
            }
        } else if ("OUT".equals(existing.getMovementType())) {
            productRepository.addStock(existing.getProductId(), existing.getQuantity());
        }

        stockMovementRepository.deleteById(movementId);
        auditService.log("STOCK_MOVEMENT_DELETED", "STOCK_MOVEMENT", String.valueOf(movementId),
                "Deleted movement #" + movementId + " (" + existing.getMovementType() + " qty=" + existing.getQuantity() + ")");
    }
}
