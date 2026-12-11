package com.ceng454.market.controller;

import com.ceng454.market.security.CustomUserDetails;
import com.ceng454.market.service.InventoryService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/stock")
public class StockController {

    private final InventoryService inventoryService;

    public StockController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'stock_movements', 'SELECT')")
    public String stockPage(Model model) {
        model.addAttribute("activePage", "stock");
        model.addAttribute("products", inventoryService.findProductsForPicker(null, 100));
        model.addAttribute("movements", inventoryService.getRecentStockMovements(50));
        return "stock/index";
    }

    @PostMapping("/record")
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'stock_movements', 'INSERT')")
    public String recordMovement(@RequestParam int productId,
                                 @RequestParam String movementType,
                                 @RequestParam int quantity,
                                 @RequestParam(required = false) String note,
                                 @AuthenticationPrincipal CustomUserDetails currentUser,
                                 RedirectAttributes redirectAttributes) {
        try {
            inventoryService.recordStockEntry(productId, currentUser.getUserId(), movementType, quantity, note);
            redirectAttributes.addFlashAttribute("successMessage", "Stock movement recorded successfully.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/stock";
    }

    @PostMapping("/{id}/update")
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'stock_movements', 'UPDATE')")
    public String updateMovement(@PathVariable int id,
                                 @RequestParam int quantity,
                                 @RequestParam(required = false) String note,
                                 RedirectAttributes redirectAttributes) {
        try {
            inventoryService.updateStockMovement(id, quantity, note);
            redirectAttributes.addFlashAttribute("successMessage", "Stock movement #" + id + " updated.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/stock";
    }

    @PostMapping("/{id}/delete")
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'stock_movements', 'DELETE')")
    public String deleteMovement(@PathVariable int id, RedirectAttributes redirectAttributes) {
        try {
            inventoryService.deleteStockMovement(id);
            redirectAttributes.addFlashAttribute("successMessage", "Stock movement #" + id + " deleted and stock reversed.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/stock";
    }
}
