package com.ceng454.market.controller;

import com.ceng454.market.repository.ProductRepository;
import com.ceng454.market.repository.SaleRepository;
import com.ceng454.market.service.InventoryService;
import com.ceng454.market.service.SalesService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/reports")
public class ReportsController {

    private final InventoryService inventoryService;
    private final SalesService salesService;
    private final ProductRepository productRepository;
    private final SaleRepository saleRepository;

    public ReportsController(InventoryService inventoryService,
                             SalesService salesService,
                             ProductRepository productRepository,
                             SaleRepository saleRepository) {
        this.inventoryService = inventoryService;
        this.salesService = salesService;
        this.productRepository = productRepository;
        this.saleRepository = saleRepository;
    }

    @GetMapping
    @PreAuthorize("@perm.hasSystemPrivilege(authentication, 'VIEW_REPORTS')")
    public String reportsPage(Model model) {
        model.addAttribute("activePage", "reports");
        model.addAttribute("lowStockProducts", inventoryService.getLowStockProducts());
        model.addAttribute("topSellingProducts", salesService.getTopSellingProducts(10));
        model.addAttribute("dailySales", salesService.getDailySalesSummary(14));
        model.addAttribute("categorySales", salesService.getSalesByCategory());
        model.addAttribute("inventoryValue", productRepository.calculateTotalInventoryValue());
        model.addAttribute("totalRevenue", saleRepository.calculateTotalSalesRevenue());
        model.addAttribute("totalSalesCount", saleRepository.countTotalSales());
        return "reports/index";
    }
}
