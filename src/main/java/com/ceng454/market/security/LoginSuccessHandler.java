package com.ceng454.market.security;

import com.ceng454.market.repository.AuditLogRepository;
import com.ceng454.market.repository.UserRepository;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
public class LoginSuccessHandler extends SavedRequestAwareAuthenticationSuccessHandler {

    private final UserRepository userRepository;
    private final AuditLogRepository auditLogRepository;

    public LoginSuccessHandler(UserRepository userRepository, AuditLogRepository auditLogRepository) {
        this.userRepository = userRepository;
        this.auditLogRepository = auditLogRepository;
        setDefaultTargetUrl("/");
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request,
                                        HttpServletResponse response,
                                        Authentication authentication) throws ServletException, IOException {
        Object principal = authentication.getPrincipal();
        if (principal instanceof CustomUserDetails details) {
            userRepository.updateLastLogin(details.getUsername());
            auditLogRepository.insert(
                    details.getUserId(),
                    details.getUsername(),
                    "LOGIN",
                    "USER",
                    String.valueOf(details.getUserId()),
                    "User logged in with role " + details.getRole()
            );
        }
        super.onAuthenticationSuccess(request, response, authentication);
    }
}
