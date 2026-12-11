package com.ceng454.market.controller;

import com.ceng454.market.model.Product;
import com.ceng454.market.model.Supplier;
import com.ceng454.market.security.CustomUserDetails;
import com.ceng454.market.service.AdminService;
import com.ceng454.market.service.InventoryService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/products")
public class ProductController {

    private static final int PAGE_SIZE = 50;

    private final InventoryService inventoryService;
    private final AdminService adminService;

    public ProductController(InventoryService inventoryService, AdminService adminService) {
        this.inventoryService = inventoryService;
        this.adminService = adminService;
    }

    @GetMapping
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'products', 'SELECT')")
    public String listProducts(@RequestParam(required = false) String keyword,
                               @RequestParam(required = false) Integer categoryId,
                               @RequestParam(defaultValue = "false") boolean lowStockOnly,
                               @RequestParam(defaultValue = "0") int page,
                               Model model) {
        int safePage = Math.max(0, page);
        int totalItems = inventoryService.countProducts(keyword, categoryId, lowStockOnly);
        int totalPages = Math.max(1, (int) Math.ceil((double) totalItems / PAGE_SIZE));
        if (safePage >= totalPages) {
            safePage = totalPages - 1;
        }

        model.addAttribute("activePage", "products");
        model.addAttribute("products", inventoryService.searchProductsPaged(keyword, categoryId, lowStockOnly, safePage, PAGE_SIZE));
        model.addAttribute("categories", inventoryService.getAllCategories());
        model.addAttribute("keyword", keyword != null ? keyword : "");
        model.addAttribute("selectedCategoryId", categoryId);
        model.addAttribute("lowStockOnly", lowStockOnly);
        model.addAttribute("currentPage", safePage);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("totalItems", totalItems);
        return "products/list";
    }

    @GetMapping("/api/search")
    @ResponseBody
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'products', 'SELECT')")
    public List<Map<String, Object>> quickSearch(@RequestParam(required = false) String q) {
        return inventoryService.findProductsForPicker(q, 40).stream()
                .map(p -> Map.<String, Object>of(
                        "productId", p.getProductId(),
                        "sku", p.getSku(),
                        "name", p.getName(),
                        "unitPrice", p.getUnitPrice(),
                        "stockQuantity", p.getStockQuantity()
                ))
                .toList();
    }

    @GetMapping("/api/suppliers")
    @ResponseBody
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'suppliers', 'SELECT') or @perm.hasTablePrivilege(authentication, 'products', 'INSERT') or @perm.hasTablePrivilege(authentication, 'products', 'UPDATE')")
    public List<Map<String, Object>> quickSupplierSearch(@RequestParam(required = false) String q) {
        return inventoryService.searchSuppliersPaged(q, 0, 50).stream()
                .map(s -> Map.<String, Object>of(
                        "supplierId", s.getSupplierId(),
                        "name", s.getName()
                ))
                .toList();
    }

    @GetMapping("/new")
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'products', 'INSERT')")
    public String showCreateForm(Model model) {
        Product product = new Product();
        int defaultThreshold = Integer.parseInt(adminService.getSetting("default_low_stock_threshold", "10"));
        product.setMinStockLevel(defaultThreshold);
        product.setActive(true);

        model.addAttribute("activePage", "products");
        model.addAttribute("product", product);
        model.addAttribute("categories", inventoryService.getAllCategories());
        model.addAttribute("suppliers", inventoryService.searchSuppliersPaged(null, 0, 100));
        model.addAttribute("isEdit", false);
        return "products/form";
    }

    @PostMapping("/create")
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'products', 'INSERT')")
    public String createProduct(@RequestParam String sku,
                                @RequestParam String name,
                                @RequestParam Integer categoryId,
                                @RequestParam Integer supplierId,
                                @RequestParam BigDecimal unitPrice,
                                @RequestParam int stockQuantity,
                                @RequestParam int minStockLevel,
                                @RequestParam(defaultValue = "false") boolean active,
                                @AuthenticationPrincipal CustomUserDetails currentUser,
                                RedirectAttributes redirectAttributes) {
        try {
            Product p = new Product();
            p.setSku(sku.trim());
            p.setName(name.trim());
            p.setCategoryId(categoryId);
            p.setSupplierId(supplierId);
            p.setUnitPrice(unitPrice);
            p.setStockQuantity(stockQuantity);
            p.setMinStockLevel(minStockLevel);
            p.setActive(active);

            inventoryService.createProduct(p, currentUser.getUserId());
            redirectAttributes.addFlashAttribute("successMessage", "Product '" + p.getName() + "' created successfully.");
            return "redirect:/products";
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Could not create product: " + e.getMessage());
            return "redirect:/products/new";
        }
    }

    @GetMapping("/{id}/edit")
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'products', 'UPDATE')")
    public String showEditForm(@PathVariable int id, Model model, RedirectAttributes redirectAttributes) {
        Product product = inventoryService.getProductById(id).orElse(null);
        if (product == null) {
            redirectAttributes.addFlashAttribute("errorMessage", "Product not found.");
            return "redirect:/products";
        }
        List<Supplier> supplierOptions = new java.util.ArrayList<>(inventoryService.searchSuppliersPaged(null, 0, 100));
        if (product.getSupplierId() != null &&
                supplierOptions.stream().noneMatch(s -> s.getSupplierId().equals(product.getSupplierId()))) {
            inventoryService.getSupplierById(product.getSupplierId()).ifPresent(s -> supplierOptions.add(0, s));
        }
        model.addAttribute("activePage", "products");
        model.addAttribute("product", product);
        model.addAttribute("categories", inventoryService.getAllCategories());
        model.addAttribute("suppliers", supplierOptions);
        model.addAttribute("isEdit", true);
        return "products/form";
    }

    @PostMapping("/{id}/update")
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'products', 'UPDATE')")
    public String updateProduct(@PathVariable int id,
                                @RequestParam String sku,
                                @RequestParam String name,
                                @RequestParam Integer categoryId,
                                @RequestParam Integer supplierId,
                                @RequestParam BigDecimal unitPrice,
                                @RequestParam int minStockLevel,
                                @RequestParam(defaultValue = "false") boolean active,
                                RedirectAttributes redirectAttributes) {
        try {
            Product p = new Product();
            p.setProductId(id);
            p.setSku(sku.trim());
            p.setName(name.trim());
            p.setCategoryId(categoryId);
            p.setSupplierId(supplierId);
            p.setUnitPrice(unitPrice);
            p.setMinStockLevel(minStockLevel);
            p.setActive(active);

            inventoryService.updateProduct(p);
            redirectAttributes.addFlashAttribute("successMessage", "Product updated successfully.");
            return "redirect:/products";
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Could not update product: " + e.getMessage());
            return "redirect:/products/" + id + "/edit";
        }
    }

    @PostMapping("/{id}/toggle-active")
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'products', 'UPDATE')")
    public String toggleProductActive(@PathVariable int id, RedirectAttributes redirectAttributes) {
        try {
            Product existing = inventoryService.getProductById(id)
                    .orElseThrow(() -> new IllegalArgumentException("Product not found."));
            existing.setActive(!existing.isActive());
            inventoryService.updateProduct(existing);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Product '" + existing.getName() + "' marked as " + (existing.isActive() ? "Active" : "Inactive") + ".");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/products";
    }

    @PostMapping("/{id}/delete")
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'products', 'DELETE')")
    public String deleteProduct(@PathVariable int id, RedirectAttributes redirectAttributes) {
        try {
            inventoryService.deleteProduct(id);
            redirectAttributes.addFlashAttribute("successMessage", "Product deleted.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Cannot delete product (it may be referenced by past sales): " + e.getMessage());
        }
        return "redirect:/products";
    }
}
