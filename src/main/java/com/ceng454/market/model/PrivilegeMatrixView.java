package com.ceng454.market.model;

import java.util.Map;
import java.util.Set;

/**
 * Clean view helper for checking role privileges in Thymeleaf templates
 * without nested SpEL map bracket indexing.
 */
public class PrivilegeMatrixView {
    private final Map<String, Map<String, Set<String>>> roleTablePrivs;
    private final Map<String, Set<String>> roleSystemPrivs;

    public PrivilegeMatrixView(Map<String, Map<String, Set<String>>> roleTablePrivs,
                               Map<String, Set<String>> roleSystemPrivs) {
        this.roleTablePrivs = roleTablePrivs != null ? roleTablePrivs : Map.of();
        this.roleSystemPrivs = roleSystemPrivs != null ? roleSystemPrivs : Map.of();
    }

    public boolean hasTablePrivilege(String roleCode, String tableName, String privilegeType) {
        if ("ADMIN".equals(roleCode)) {
            return true;
        }
        Map<String, Set<String>> perTable = roleTablePrivs.get(roleCode);
        if (perTable == null) {
            return false;
        }
        Set<String> privs = perTable.get(tableName);
        return privs != null && privs.contains(privilegeType);
    }

    public boolean hasSystemPrivilege(String roleCode, String privilegeName) {
        if ("ADMIN".equals(roleCode)) {
            return true;
        }
        Set<String> privs = roleSystemPrivs.get(roleCode);
        return privs != null && privs.contains(privilegeName);
    }
}
