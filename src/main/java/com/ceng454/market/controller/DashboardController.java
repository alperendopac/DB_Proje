package com.ceng454.market.controller;

import com.ceng454.market.repository.CategoryRepository;
import com.ceng454.market.repository.EmployeeRepository;
import com.ceng454.market.repository.ProductRepository;
import com.ceng454.market.repository.SaleRepository;
import com.ceng454.market.repository.SupplierRepository;
import com.ceng454.market.repository.UserRepository;
import com.ceng454.market.security.PermissionService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class DashboardController {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final SupplierRepository supplierRepository;
    private final SaleRepository saleRepository;
    private final UserRepository userRepository;
    private final EmployeeRepository employeeRepository;
    private final PermissionService permissionService;

    public DashboardController(ProductRepository productRepository,
                               CategoryRepository categoryRepository,
                               SupplierRepository supplierRepository,
                               SaleRepository saleRepository,
                               UserRepository userRepository,
                               EmployeeRepository employeeRepository,
                               PermissionService permissionService) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.supplierRepository = supplierRepository;
        this.saleRepository = saleRepository;
        this.userRepository = userRepository;
        this.employeeRepository = employeeRepository;
        this.permissionService = permissionService;
    }

    @GetMapping("/")
    public String dashboard(Model model) {
        model.addAttribute("activePage", "dashboard");
        model.addAttribute("totalProducts", productRepository.countAll());
        model.addAttribute("totalCategories", categoryRepository.countAll());
        model.addAttribute("totalSuppliers", supplierRepository.countAll());
        model.addAttribute("totalUsers", userRepository.countAll());
        model.addAttribute("lowStockCount", productRepository.countLowStock());
        model.addAttribute("inventoryValue", productRepository.calculateTotalInventoryValue());
        model.addAttribute("todayRevenue", saleRepository.calculateTodaySalesRevenue());
        model.addAttribute("totalRevenue", saleRepository.calculateTotalSalesRevenue());
        model.addAttribute("totalSalesCount", saleRepository.countTotalSales());

        model.addAttribute("lowStockProducts", productRepository.findLowStockProducts());
        if (permissionService.can("sales", "SELECT")) {
            model.addAttribute("recentSales", saleRepository.findRecentSales(5));
        } else {
            model.addAttribute("recentSales", java.util.List.of());
        }
        if (permissionService.can("calisanlar", "SELECT")) {
            model.addAttribute("totalEmployees", employeeRepository.countAll());
        } else {
            model.addAttribute("totalEmployees", 0);
        }
        return "dashboard";
    }
}
