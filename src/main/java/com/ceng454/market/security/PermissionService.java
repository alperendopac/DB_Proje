package com.ceng454.market.security;

import com.ceng454.market.repository.AccessControlRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Dynamic, real-time authorization evaluator backed by role_table_privileges
 * and role_system_privileges in PostgreSQL.
 * Any GRANT or REVOKE performed by an Admin takes effect immediately on the next request.
 */
@Service("perm")
public class PermissionService {

    private final AccessControlRepository accessControlRepository;

    public PermissionService(AccessControlRepository accessControlRepository) {
        this.accessControlRepository = accessControlRepository;
    }

    public boolean hasTablePrivilege(Authentication authentication, String tableName, String privilegeType) {
        String roleCode = extractRoleCode(authentication);
        if (roleCode == null) {
            return false;
        }
        if ("ADMIN".equals(roleCode)) {
            return true;
        }
        return accessControlRepository.hasTablePrivilege(roleCode, tableName, privilegeType);
    }

    public boolean hasSystemPrivilege(Authentication authentication, String privilegeName) {
        String roleCode = extractRoleCode(authentication);
        if (roleCode == null) {
            return false;
        }
        if ("ADMIN".equals(roleCode)) {
            return true;
        }
        return accessControlRepository.hasSystemPrivilege(roleCode, privilegeName);
    }

    public boolean can(String tableName, String privilegeType) {
        return hasTablePrivilege(SecurityContextHolder.getContext().getAuthentication(), tableName, privilegeType);
    }

    public boolean canSystem(String privilegeName) {
        return hasSystemPrivilege(SecurityContextHolder.getContext().getAuthentication(), privilegeName);
    }

    public Map<String, Set<String>> getCurrentUserTablePrivileges() {
        String roleCode = extractRoleCode(SecurityContextHolder.getContext().getAuthentication());
        if (roleCode == null) {
            return Map.of();
        }
        if ("ADMIN".equals(roleCode)) {
            Map<String, Set<String>> all = new LinkedHashMap<>();
            for (String table : accessControlRepository.findLiveManageableTableNames()) {
                all.put(table, new LinkedHashSet<>(AccessControlRepository.OBJECT_PRIVILEGES));
            }
            return all;
        }
        return accessControlRepository.findTablePrivilegesByRole(roleCode);
    }

    public Set<String> getCurrentUserSystemPrivileges() {
        String roleCode = extractRoleCode(SecurityContextHolder.getContext().getAuthentication());
        if (roleCode == null) {
            return Set.of();
        }
        if ("ADMIN".equals(roleCode)) {
            return new LinkedHashSet<>(AccessControlRepository.SYSTEM_PRIVILEGES);
        }
        return accessControlRepository.findSystemPrivilegesByRole(roleCode);
    }

    private String extractRoleCode(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof CustomUserDetails cud) {
            return cud.getRole();
        }
        for (GrantedAuthority ga : authentication.getAuthorities()) {
            String auth = ga.getAuthority();
            if (auth != null && auth.startsWith("ROLE_")) {
                return auth.substring("ROLE_".length());
            }
        }
        return null;
    }
}
