package com.ceng454.market.service;

import com.ceng454.market.model.AuditLog;
import com.ceng454.market.model.SystemSetting;
import com.ceng454.market.model.TableStat;
import com.ceng454.market.model.User;
import com.ceng454.market.repository.AccessControlRepository;
import com.ceng454.market.repository.AuditLogRepository;
import com.ceng454.market.repository.SystemOperationsRepository;
import com.ceng454.market.repository.SystemSettingRepository;
import com.ceng454.market.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class AdminService {

    private final UserRepository userRepository;
    private final AccessControlRepository accessControlRepository;
    private final SystemSettingRepository systemSettingRepository;
    private final AuditLogRepository auditLogRepository;
    private final SystemOperationsRepository systemOperationsRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public AdminService(UserRepository userRepository,
                        AccessControlRepository accessControlRepository,
                        SystemSettingRepository systemSettingRepository,
                        AuditLogRepository auditLogRepository,
                        SystemOperationsRepository systemOperationsRepository,
                        PasswordEncoder passwordEncoder,
                        AuditService auditService) {
        this.userRepository = userRepository;
        this.accessControlRepository = accessControlRepository;
        this.systemSettingRepository = systemSettingRepository;
        this.auditLogRepository = auditLogRepository;
        this.systemOperationsRepository = systemOperationsRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    // --- User Management ---

    public List<User> getAllUsers() {
        return userRepository.findAll();
    }

    public Optional<User> getUserById(int userId) {
        return userRepository.findById(userId);
    }

    @Transactional
    public int createUser(String username, String fullName, String email, String rawPassword, String role, boolean active) {
        String cleanUsername = username.trim();
        if (userRepository.findByUsername(cleanUsername).isPresent()) {
            throw new IllegalStateException("Username '" + cleanUsername + "' already exists.");
        }
        if (role == null || !accessControlRepository.roleExists(role)) {
            throw new IllegalArgumentException("Invalid role: " + role);
        }
        if (rawPassword == null || rawPassword.length() < 6) {
            throw new IllegalArgumentException("Password must be at least 6 characters.");
        }

        User user = new User();
        user.setUsername(cleanUsername);
        user.setFullName(fullName.trim());
        user.setEmail(email.trim());
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setRole(role);
        user.setActive(active);

        int newId = userRepository.insert(user);
        auditService.log("USER_CREATED", "USER", String.valueOf(newId),
                "Created user '" + cleanUsername + "' with role " + role);
        return newId;
    }

    @Transactional
    public void updateUser(int userId, String fullName, String email, String role, boolean active, int currentAdminId) {
        User existing = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found."));

        if (role == null || !accessControlRepository.roleExists(role)) {
            throw new IllegalArgumentException("Invalid role: " + role);
        }
        if (userId == currentAdminId && !active) {
            throw new IllegalStateException("You cannot deactivate your own currently logged-in admin account.");
        }
        if (userId == currentAdminId && !"ADMIN".equals(role)) {
            throw new IllegalStateException("You cannot remove your own ADMIN role.");
        }
        if ("ADMIN".equals(existing.getRole()) && existing.isActive()
                && (!"ADMIN".equals(role) || !active)
                && userRepository.countActiveAdmins() <= 1) {
            throw new IllegalStateException("Cannot demote or deactivate the last active administrator.");
        }

        userRepository.updateUserDetails(userId, fullName.trim(), email.trim(), role, active);
        auditService.log("USER_UPDATED", "USER", String.valueOf(userId),
                "Updated user '" + existing.getUsername() + "' (role=" + role + ", active=" + active + ")");
    }

    @Transactional
    public void toggleUserStatus(int userId, int currentAdminId) {
        User existing = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found."));

        if (userId == currentAdminId) {
            throw new IllegalStateException("You cannot deactivate your own account.");
        }
        boolean targetStatus = !existing.isActive();
        if (!targetStatus && "ADMIN".equals(existing.getRole()) && userRepository.countActiveAdmins() <= 1) {
            throw new IllegalStateException("Cannot deactivate the last active administrator.");
        }

        userRepository.updateActiveStatus(userId, targetStatus);
        auditService.log("USER_STATUS_CHANGED", "USER", String.valueOf(userId),
                "Set user '" + existing.getUsername() + "' active=" + targetStatus);
    }

    @Transactional
    public void resetUserPassword(int userId, String newPassword) {
        if (newPassword == null || newPassword.length() < 6) {
            throw new IllegalArgumentException("New password must be at least 6 characters.");
        }
        User existing = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found."));
        userRepository.updatePassword(userId, passwordEncoder.encode(newPassword));
        auditService.log("USER_PASSWORD_RESET", "USER", String.valueOf(userId),
                "Reset password for user '" + existing.getUsername() + "'");
    }

    @Transactional
    public void deleteUser(int userId, int currentAdminId) {
        if (userId == currentAdminId) {
            throw new IllegalStateException("You cannot delete your own currently logged-in account.");
        }
        User existing = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found."));
        if ("ADMIN".equals(existing.getRole()) && existing.isActive() && userRepository.countActiveAdmins() <= 1) {
            throw new IllegalStateException("Cannot delete the last active administrator.");
        }
        userRepository.deleteById(userId);
        auditService.log("USER_DELETED", "USER", String.valueOf(userId),
                "Deleted user '" + existing.getUsername() + "'");
    }

    // --- System Settings & Operations ---

    public List<SystemSetting> getAllSettings() {
        return systemSettingRepository.findAll();
    }

    public String getSetting(String key, String fallback) {
        return systemSettingRepository.findValueByKey(key).orElse(fallback);
    }

    @Transactional
    public void updateSetting(String key, String value, int adminUserId) {
        systemSettingRepository.updateValue(key, value.trim(), adminUserId);
        auditService.log("SETTING_UPDATED", "SYSTEM_SETTING", key,
                "Updated setting '" + key + "' to '" + value.trim() + "'");
    }

    @Transactional
    public int applyGlobalLowStockThreshold(int threshold, int adminUserId) {
        if (threshold < 0) {
            throw new IllegalArgumentException("Threshold cannot be negative.");
        }
        systemSettingRepository.updateValue("default_low_stock_threshold", String.valueOf(threshold), adminUserId);
        int affected = systemOperationsRepository.applyGlobalLowStockThresholdToAllProducts(threshold);
        auditService.log("GLOBAL_THRESHOLD_APPLIED", "PRODUCT", "ALL",
                "Applied min_stock_level=" + threshold + " to " + affected + " products");
        return affected;
    }

    public List<TableStat> getDatabaseTableStats() {
        return systemOperationsRepository.getTableRowCounts();
    }

    public String getPostgreSqlVersion() {
        return systemOperationsRepository.getPostgreSqlVersion();
    }

    public String getDatabaseSize() {
        return systemOperationsRepository.getDatabaseSizePretty();
    }

    // --- Audit Logs ---

    public List<AuditLog> searchAuditLogs(String actionType, String username, int limit) {
        return auditLogRepository.search(actionType, username, limit);
    }

    public List<String> getAuditActionTypes() {
        return auditLogRepository.findDistinctActionTypes();
    }

    @Transactional
    public int purgeOldAuditLogs(int olderThanDays) {
        if (olderThanDays < 1) {
            throw new IllegalArgumentException("Days must be at least 1.");
        }
        int deleted = auditLogRepository.purgeOlderThanDays(olderThanDays);
        auditService.log("AUDIT_LOGS_PURGED", "AUDIT_LOG", "BULK",
                "Purged " + deleted + " audit log entries older than " + olderThanDays + " days");
        return deleted;
    }
}
