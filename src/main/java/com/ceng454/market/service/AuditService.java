package com.ceng454.market.service;

import com.ceng454.market.repository.AuditLogRepository;
import com.ceng454.market.security.CustomUserDetails;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    public void log(String actionType, String targetEntity, String targetId, String details) {
        Integer userId = null;
        String username = "SYSTEM";

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof CustomUserDetails cud) {
            userId = cud.getUserId();
            username = cud.getUsername();
        }
        auditLogRepository.insert(userId, username, actionType, targetEntity, targetId, details);
    }

    public void logAs(Integer userId, String username, String actionType, String targetEntity, String targetId, String details) {
        auditLogRepository.insert(userId, username, actionType, targetEntity, targetId, details);
    }
}
