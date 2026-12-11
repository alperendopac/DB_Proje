package com.ceng454.market.controller;

import com.ceng454.market.model.RoleInfo;
import com.ceng454.market.repository.AccessControlRepository;
import com.ceng454.market.repository.ProductRepository;
import com.ceng454.market.repository.SystemSettingRepository;
import com.ceng454.market.security.CustomUserDetails;
import com.ceng454.market.security.PermissionService;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.Map;
import java.util.Set;

@ControllerAdvice
public class GlobalViewAttributes {

    private final SystemSettingRepository systemSettingRepository;
    private final ProductRepository productRepository;
    private final AccessControlRepository accessControlRepository;
    private final PermissionService permissionService;

    public GlobalViewAttributes(SystemSettingRepository systemSettingRepository,
                                ProductRepository productRepository,
                                AccessControlRepository accessControlRepository,
                                PermissionService permissionService) {
        this.systemSettingRepository = systemSettingRepository;
        this.productRepository = productRepository;
        this.accessControlRepository = accessControlRepository;
        this.permissionService = permissionService;
    }

    @ModelAttribute("marketName")
    public String marketName() {
        return systemSettingRepository.findValueByKey("market_name").orElse("Market Inventory System");
    }

    @ModelAttribute("currencySymbol")
    public String currencySymbol() {
        return systemSettingRepository.findValueByKey("currency_symbol").orElse("$");
    }

    @ModelAttribute("salesEnabled")
    public boolean salesEnabled() {
        return systemSettingRepository.findValueByKey("sales_enabled")
                .map(v -> !"false".equalsIgnoreCase(v.trim()))
                .orElse(true);
    }

    @ModelAttribute("globalLowStockCount")
    public int globalLowStockCount() {
        try {
            return productRepository.countLowStock();
        } catch (Exception e) {
            return 0;
        }
    }

    @ModelAttribute("currentUsername")
    public String currentUsername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof CustomUserDetails cud) {
            return cud.getUsername();
        }
        return "";
    }

    @ModelAttribute("currentUserRole")
    public String currentUserRole() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof CustomUserDetails cud) {
            return cud.getRole();
        }
        return "";
    }

    @ModelAttribute("currentRoleDisplayName")
    public String currentRoleDisplayName() {
        String roleCode = currentUserRole();
        if (roleCode.isEmpty()) {
            return "";
        }
        try {
            return accessControlRepository.findRoleByCode(roleCode)
                    .map(RoleInfo::getDisplayName)
                    .orElse(roleCode);
        } catch (Exception e) {
            return roleCode;
        }
    }

    @ModelAttribute("currentTablePrivs")
    public Map<String, Set<String>> currentTablePrivs() {
        try {
            return permissionService.getCurrentUserTablePrivileges();
        } catch (Exception e) {
            return Map.of();
        }
    }

    @ModelAttribute("currentSystemPrivs")
    public Set<String> currentSystemPrivs() {
        try {
            return permissionService.getCurrentUserSystemPrivileges();
        } catch (Exception e) {
            return Set.of();
        }
    }
}
