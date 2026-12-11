package com.ceng454.market.controller;

import com.ceng454.market.model.Sale;
import com.ceng454.market.security.CustomUserDetails;
import com.ceng454.market.service.InventoryService;
import com.ceng454.market.service.SalesService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
@RequestMapping("/sales")
public class SalesController {

    private final SalesService salesService;
    private final InventoryService inventoryService;

    public SalesController(SalesService salesService, InventoryService inventoryService) {
        this.salesService = salesService;
        this.inventoryService = inventoryService;
    }

    @GetMapping
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'sales', 'SELECT')")
    public String salesPage(Model model) {
        model.addAttribute("activePage", "sales");
        model.addAttribute("products", inventoryService.getAllActiveProducts());
        model.addAttribute("recentSales", salesService.getRecentSales(30));
        return "sales/index";
    }

    @PostMapping("/record")
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'sales', 'INSERT')")
    public String recordSale(@RequestParam(required = false) String customerName,
                             @RequestParam(value = "productIds", required = false) List<Integer> productIds,
                             @RequestParam(value = "quantities", required = false) List<Integer> quantities,
                             @AuthenticationPrincipal CustomUserDetails currentUser,
                             RedirectAttributes redirectAttributes) {
        try {
            int saleId = salesService.recordSale(currentUser.getUserId(), customerName, productIds, quantities);
            redirectAttributes.addFlashAttribute("successMessage", "Sale #" + saleId + " completed and stock updated.");
            return "redirect:/sales/" + saleId;
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/sales";
        }
    }

    @GetMapping("/{id}")
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'sales', 'SELECT')")
    public String saleDetail(@PathVariable int id, Model model, RedirectAttributes redirectAttributes) {
        Sale sale = salesService.getSaleDetails(id).orElse(null);
        if (sale == null) {
            redirectAttributes.addFlashAttribute("errorMessage", "Sale record not found.");
            return "redirect:/sales";
        }
        model.addAttribute("activePage", "sales");
        model.addAttribute("sale", sale);
        return "sales/detail";
    }

    @PostMapping("/{id}/update")
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'sales', 'UPDATE')")
    public String updateSaleCustomer(@PathVariable int id,
                                     @RequestParam String customerName,
                                     RedirectAttributes redirectAttributes) {
        try {
            salesService.updateSaleCustomer(id, customerName);
            redirectAttributes.addFlashAttribute("successMessage", "Sale #" + id + " updated.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/sales/" + id;
    }

    @PostMapping("/{id}/delete")
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'sales', 'DELETE')")
    public String deleteSale(@PathVariable int id,
                             @AuthenticationPrincipal CustomUserDetails currentUser,
                             RedirectAttributes redirectAttributes) {
        try {
            salesService.deleteSaleAndRestoreStock(id, currentUser.getUserId());
            redirectAttributes.addFlashAttribute("successMessage", "Sale #" + id + " deleted and item stock restored.");
            return "redirect:/sales";
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/sales/" + id;
        }
    }
}
