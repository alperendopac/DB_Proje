package com.ceng454.market.controller;

import com.ceng454.market.service.InventoryService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/categories")
public class CategoryController {

    private final InventoryService inventoryService;

    public CategoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'categories', 'SELECT')")
    public String listCategories(Model model) {
        model.addAttribute("activePage", "categories");
        model.addAttribute("categories", inventoryService.getAllCategories());
        return "categories/list";
    }

    @PostMapping("/create")
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'categories', 'INSERT')")
    public String createCategory(@RequestParam String name,
                                 @RequestParam(required = false) String description,
                                 RedirectAttributes redirectAttributes) {
        try {
            inventoryService.createCategory(name, description);
            redirectAttributes.addFlashAttribute("successMessage", "Category '" + name + "' added.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Error creating category: " + e.getMessage());
        }
        return "redirect:/categories";
    }

    @PostMapping("/{id}/update")
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'categories', 'UPDATE')")
    public String updateCategory(@PathVariable int id,
                                 @RequestParam String name,
                                 @RequestParam(required = false) String description,
                                 RedirectAttributes redirectAttributes) {
        try {
            inventoryService.updateCategory(id, name, description);
            redirectAttributes.addFlashAttribute("successMessage", "Category updated.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Error updating category: " + e.getMessage());
        }
        return "redirect:/categories";
    }

    @PostMapping("/{id}/delete")
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'categories', 'DELETE')")
    public String deleteCategory(@PathVariable int id, RedirectAttributes redirectAttributes) {
        try {
            inventoryService.deleteCategory(id);
            redirectAttributes.addFlashAttribute("successMessage", "Category deleted.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/categories";
    }
}
