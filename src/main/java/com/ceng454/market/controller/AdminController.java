package com.ceng454.market.controller;

import com.ceng454.market.model.User;
import com.ceng454.market.repository.AccessControlRepository;
import com.ceng454.market.security.CustomUserDetails;
import com.ceng454.market.service.AccessControlService;
import com.ceng454.market.service.AdminService;
import com.ceng454.market.service.ExcelDatasetImporter;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
@RequestMapping("/admin")
public class AdminController {

    private final AdminService adminService;
    private final AccessControlService accessControlService;
    private final ExcelDatasetImporter excelDatasetImporter;

    public AdminController(AdminService adminService,
                           AccessControlService accessControlService,
                           ExcelDatasetImporter excelDatasetImporter) {
        this.adminService = adminService;
        this.accessControlService = accessControlService;
        this.excelDatasetImporter = excelDatasetImporter;
    }

    // ==================== USER MANAGEMENT ====================

    @GetMapping("/users")
    public String listUsers(Model model) {
        model.addAttribute("activePage", "admin-users");
        model.addAttribute("users", adminService.getAllUsers());
        model.addAttribute("roles", accessControlService.getAllRoles());
        return "admin/users";
    }

    @PostMapping("/users/create")
    public String createUser(@RequestParam String username,
                             @RequestParam String fullName,
                             @RequestParam String email,
                             @RequestParam String password,
                             @RequestParam String role,
                             @RequestParam(defaultValue = "false") boolean active,
                             RedirectAttributes redirectAttributes) {
        try {
            adminService.createUser(username, fullName, email, password, role, active);
            redirectAttributes.addFlashAttribute("successMessage", "User '" + username + "' created successfully.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Could not create user: " + e.getMessage());
        }
        return "redirect:/admin/users";
    }

    @GetMapping("/users/{id}/edit")
    public String editUserForm(@PathVariable int id, Model model, RedirectAttributes redirectAttributes) {
        User user = adminService.getUserById(id).orElse(null);
        if (user == null) {
            redirectAttributes.addFlashAttribute("errorMessage", "User not found.");
            return "redirect:/admin/users";
        }
        model.addAttribute("activePage", "admin-users");
        model.addAttribute("editUser", user);
        model.addAttribute("roles", accessControlService.getAllRoles());
        return "admin/user-edit";
    }

    @PostMapping("/users/{id}/update")
    public String updateUser(@PathVariable int id,
                             @RequestParam String fullName,
                             @RequestParam String email,
                             @RequestParam String role,
                             @RequestParam(defaultValue = "false") boolean active,
                             @AuthenticationPrincipal CustomUserDetails currentUser,
                             RedirectAttributes redirectAttributes) {
        try {
            adminService.updateUser(id, fullName, email, role, active, currentUser.getUserId());
            redirectAttributes.addFlashAttribute("successMessage", "User updated successfully.");
            return "redirect:/admin/users";
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/admin/users/" + id + "/edit";
        }
    }

    @PostMapping("/users/{id}/toggle-status")
    public String toggleStatus(@PathVariable int id,
                               @AuthenticationPrincipal CustomUserDetails currentUser,
                               RedirectAttributes redirectAttributes) {
        try {
            adminService.toggleUserStatus(id, currentUser.getUserId());
            redirectAttributes.addFlashAttribute("successMessage", "User status updated.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/users/{id}/reset-password")
    public String resetPassword(@PathVariable int id,
                                @RequestParam String newPassword,
                                RedirectAttributes redirectAttributes) {
        try {
            adminService.resetUserPassword(id, newPassword);
            redirectAttributes.addFlashAttribute("successMessage", "Password reset successfully.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/users/" + id + "/edit";
    }

    @PostMapping("/users/{id}/delete")
    public String deleteUser(@PathVariable int id,
                             @AuthenticationPrincipal CustomUserDetails currentUser,
                             RedirectAttributes redirectAttributes) {
        try {
            adminService.deleteUser(id, currentUser.getUserId());
            redirectAttributes.addFlashAttribute("successMessage", "User deleted.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Could not delete user (users with recorded sales/stock movements should be deactivated instead): " + e.getMessage());
        }
        return "redirect:/admin/users";
    }

    // ==================== SYSTEM OPERATIONS ====================

    @GetMapping("/operations")
    public String systemOperations(Model model) {
        model.addAttribute("activePage", "admin-operations");
        model.addAttribute("settings", adminService.getAllSettings());
        model.addAttribute("tableStats", adminService.getDatabaseTableStats());
        model.addAttribute("pgVersion", adminService.getPostgreSqlVersion());
        model.addAttribute("dbSize", adminService.getDatabaseSize());
        model.addAttribute("datasetFileExists", excelDatasetImporter.datasetFileExists());
        model.addAttribute("datasetPath", excelDatasetImporter.getDatasetPath());
        return "admin/operations";
    }

    @PostMapping("/operations/import-dataset")
    public String importExcelDataset(@AuthenticationPrincipal CustomUserDetails currentUser,
                                     RedirectAttributes redirectAttributes) {
        try {
            ExcelDatasetImporter.ImportResult res = excelDatasetImporter.importFromExcel(
                    currentUser.getUserId(),
                    currentUser.getUsername()
            );
            redirectAttributes.addFlashAttribute("successMessage",
                    "Excel dataset imported: " + res.productsInserted() + " new products, " +
                    res.categoriesInserted() + " categories, " +
                    res.suppliersInserted() + " suppliers, " +
                    res.salesInserted() + " historical sales.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Dataset import failed: " + e.getMessage());
        }
        return "redirect:/admin/operations";
    }

    @PostMapping("/operations/settings/update")
    public String updateSetting(@RequestParam String settingKey,
                                @RequestParam String settingValue,
                                @AuthenticationPrincipal CustomUserDetails currentUser,
                                RedirectAttributes redirectAttributes) {
        try {
            adminService.updateSetting(settingKey, settingValue, currentUser.getUserId());
            redirectAttributes.addFlashAttribute("successMessage", "Setting '" + settingKey + "' updated.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Could not update setting: " + e.getMessage());
        }
        return "redirect:/admin/operations";
    }

    @PostMapping("/operations/apply-threshold")
    public String applyGlobalThreshold(@RequestParam int threshold,
                                       @AuthenticationPrincipal CustomUserDetails currentUser,
                                       RedirectAttributes redirectAttributes) {
        try {
            int updatedCount = adminService.applyGlobalLowStockThreshold(threshold, currentUser.getUserId());
            redirectAttributes.addFlashAttribute("successMessage",
                    "Applied low-stock threshold (" + threshold + ") across " + updatedCount + " products.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/operations";
    }

    // ==================== AUDIT LOGS ====================

    @GetMapping("/audit-logs")
    public String auditLogs(@RequestParam(required = false) String actionType,
                            @RequestParam(required = false) String username,
                            @RequestParam(defaultValue = "100") int limit,
                            Model model) {
        model.addAttribute("activePage", "admin-audit");
        model.addAttribute("logs", adminService.searchAuditLogs(actionType, username, limit));
        model.addAttribute("actionTypes", adminService.getAuditActionTypes());
        model.addAttribute("selectedActionType", actionType != null ? actionType : "");
        model.addAttribute("searchUsername", username != null ? username : "");
        model.addAttribute("selectedLimit", limit);
        return "admin/audit-logs";
    }

    @PostMapping("/audit-logs/purge")
    public String purgeAuditLogs(@RequestParam int days, RedirectAttributes redirectAttributes) {
        try {
            int deleted = adminService.purgeOldAuditLogs(days);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Purged " + deleted + " audit log entries older than " + days + " days.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/audit-logs";
    }

    // ==================== ROLE & PRIVILEGE CONTROL (GRANT / REVOKE) ====================

    @GetMapping("/privileges")
    public String rolePrivileges(Model model) {
        model.addAttribute("activePage", "admin-privileges");
        model.addAttribute("roles", accessControlService.getAllRoles());
        model.addAttribute("liveTables", accessControlService.getAllLiveDatabaseTables());
        model.addAttribute("manageableTables", accessControlService.getManageableDatabaseTables());
        model.addAttribute("objectPrivileges", AccessControlRepository.OBJECT_PRIVILEGES);
        model.addAttribute("systemPrivilegeDescriptions", AccessControlService.SYSTEM_PRIVILEGE_DESCRIPTIONS);
        model.addAttribute("matrix", accessControlService.getPrivilegeMatrixView());
        model.addAttribute("pgGrants", accessControlService.getPgDataDictionaryGrants());
        model.addAttribute("pgRoles", accessControlService.getPgRoleNames());
        return "admin/privileges";
    }

    @PostMapping("/privileges/role/{roleCode}/update")
    public String updateRolePrivileges(@PathVariable String roleCode,
                                       @RequestParam(value = "tablePrivs", required = false) List<String> tablePrivs,
                                       @RequestParam(value = "systemPrivs", required = false) List<String> systemPrivs,
                                       @AuthenticationPrincipal CustomUserDetails currentUser,
                                       RedirectAttributes redirectAttributes) {
        try {
            List<String> executedSql = accessControlService.updateRolePrivileges(
                    roleCode, tablePrivs, systemPrivs, currentUser.getUsername());
            if (executedSql.isEmpty()) {
                redirectAttributes.addFlashAttribute("successMessage",
                        "Privileges updated for role " + roleCode + ".");
            } else {
                redirectAttributes.addFlashAttribute("successMessage",
                        "Updated role " + roleCode + " and executed PostgreSQL DCL (" + executedSql.size() + " statements).");
                redirectAttributes.addFlashAttribute("executedSqlList", executedSql);
            }
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Could not update role privileges: " + e.getMessage());
        }
        return "redirect:/admin/privileges";
    }

    @PostMapping("/privileges/execute-dcl")
    public String executeDcl(@RequestParam String action,
                             @RequestParam String privilege,
                             @RequestParam String tableName,
                             @RequestParam String roleCode,
                             @AuthenticationPrincipal CustomUserDetails currentUser,
                             RedirectAttributes redirectAttributes) {
        try {
            String sql = accessControlService.executeDcl(
                    action, privilege, tableName, roleCode, currentUser.getUsername());
            redirectAttributes.addFlashAttribute("successMessage", "Executed DCL statement successfully.");
            redirectAttributes.addFlashAttribute("executedSqlList", List.of(sql));
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "DCL execution failed: " + e.getMessage());
        }
        return "redirect:/admin/privileges";
    }

    @PostMapping("/privileges/roles/create")
    public String createRole(@RequestParam String roleCode,
                             @RequestParam String displayName,
                             @RequestParam(required = false) String description,
                             @AuthenticationPrincipal CustomUserDetails currentUser,
                             RedirectAttributes redirectAttributes) {
        try {
            String sql = accessControlService.createRole(roleCode, displayName, description, currentUser.getUsername());
            redirectAttributes.addFlashAttribute("successMessage",
                    "Role '" + roleCode.trim().toUpperCase() + "' created in application and PostgreSQL.");
            redirectAttributes.addFlashAttribute("executedSqlList", List.of(sql));
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Could not create role: " + e.getMessage());
        }
        return "redirect:/admin/privileges";
    }

    @PostMapping("/privileges/roles/{roleCode}/delete")
    public String deleteRole(@PathVariable String roleCode,
                             @AuthenticationPrincipal CustomUserDetails currentUser,
                             RedirectAttributes redirectAttributes) {
        try {
            String sql = accessControlService.deleteRole(roleCode, currentUser.getUsername());
            redirectAttributes.addFlashAttribute("successMessage", "Role '" + roleCode + "' deleted.");
            redirectAttributes.addFlashAttribute("executedSqlList", List.of(sql));
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Could not delete role: " + e.getMessage());
        }
        return "redirect:/admin/privileges";
    }

    @PostMapping("/privileges/reset-defaults")
    public String resetDefaultPrivileges(@AuthenticationPrincipal CustomUserDetails currentUser,
                                         RedirectAttributes redirectAttributes) {
        try {
            List<String> executedSql = accessControlService.resetBuiltInDefaults(currentUser.getUsername());
            redirectAttributes.addFlashAttribute("successMessage",
                    "Restored default role privileges for EMPLOYEE, SECTION_LEAD, MANAGER, and ADMIN.");
            redirectAttributes.addFlashAttribute("executedSqlList", executedSql);
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Reset failed: " + e.getMessage());
        }
        return "redirect:/admin/privileges";
    }
}
