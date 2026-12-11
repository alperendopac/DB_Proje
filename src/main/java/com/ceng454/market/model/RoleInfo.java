package com.ceng454.market.model;

import java.time.LocalDateTime;

public class RoleInfo {
    private String roleCode;
    private String displayName;
    private String pgRoleName;
    private String description;
    private boolean system;
    private int userCount;
    private LocalDateTime createdAt;

    public String getRoleCode() {
        return roleCode;
    }

    public void setRoleCode(String roleCode) {
        this.roleCode = roleCode;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getPgRoleName() {
        return pgRoleName;
    }

    public void setPgRoleName(String pgRoleName) {
        this.pgRoleName = pgRoleName;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public boolean isSystem() {
        return system;
    }

    public void setSystem(boolean system) {
        this.system = system;
    }

    public int getUserCount() {
        return userCount;
    }

    public void setUserCount(int userCount) {
        this.userCount = userCount;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
