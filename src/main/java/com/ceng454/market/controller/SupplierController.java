package com.ceng454.market.controller;

import com.ceng454.market.model.Supplier;
import com.ceng454.market.service.InventoryService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/suppliers")
public class SupplierController {

    private static final int PAGE_SIZE = 50;

    private final InventoryService inventoryService;

    public SupplierController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'suppliers', 'SELECT')")
    public String listSuppliers(@RequestParam(required = false) String keyword,
                                @RequestParam(defaultValue = "0") int page,
                                Model model) {
        int safePage = Math.max(0, page);
        int totalItems = inventoryService.countSuppliers(keyword);
        int totalPages = Math.max(1, (int) Math.ceil((double) totalItems / PAGE_SIZE));
        if (safePage >= totalPages) {
            safePage = totalPages - 1;
        }

        model.addAttribute("activePage", "suppliers");
        model.addAttribute("suppliers", inventoryService.searchSuppliersPaged(keyword, safePage, PAGE_SIZE));
        model.addAttribute("keyword", keyword != null ? keyword : "");
        model.addAttribute("currentPage", safePage);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("totalItems", totalItems);
        return "suppliers/list";
    }

    @PostMapping("/create")
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'suppliers', 'INSERT')")
    public String createSupplier(@RequestParam String name,
                                 @RequestParam(required = false) String contactPerson,
                                 @RequestParam(required = false) String phone,
                                 @RequestParam(required = false) String email,
                                 @RequestParam(required = false) String address,
                                 RedirectAttributes redirectAttributes) {
        try {
            Supplier s = new Supplier();
            s.setName(name.trim());
            s.setContactPerson(contactPerson);
            s.setPhone(phone);
            s.setEmail(email);
            s.setAddress(address);
            inventoryService.createSupplier(s);
            redirectAttributes.addFlashAttribute("successMessage", "Supplier '" + s.getName() + "' created.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Error creating supplier: " + e.getMessage());
        }
        return "redirect:/suppliers";
    }

    @PostMapping("/{id}/update")
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'suppliers', 'UPDATE')")
    public String updateSupplier(@PathVariable int id,
                                 @RequestParam String name,
                                 @RequestParam(required = false) String contactPerson,
                                 @RequestParam(required = false) String phone,
                                 @RequestParam(required = false) String email,
                                 @RequestParam(required = false) String address,
                                 RedirectAttributes redirectAttributes) {
        try {
            Supplier s = new Supplier();
            s.setSupplierId(id);
            s.setName(name.trim());
            s.setContactPerson(contactPerson);
            s.setPhone(phone);
            s.setEmail(email);
            s.setAddress(address);
            inventoryService.updateSupplier(s);
            redirectAttributes.addFlashAttribute("successMessage", "Supplier updated.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Error updating supplier: " + e.getMessage());
        }
        return "redirect:/suppliers";
    }

    @PostMapping("/{id}/delete")
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'suppliers', 'DELETE')")
    public String deleteSupplier(@PathVariable int id, RedirectAttributes redirectAttributes) {
        try {
            inventoryService.deleteSupplier(id);
            redirectAttributes.addFlashAttribute("successMessage", "Supplier deleted.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/suppliers";
    }
}
