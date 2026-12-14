package com.invest.service;

import com.invest.domain.model.AuditLog;
import com.invest.domain.model.User;
import com.invest.repository.AuditLogRepository;
import com.invest.repository.UserRepository;
import com.invest.security.AuthenticatedUser;
import com.invest.security.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Service
public class AuditLogService {

    private static final Logger log = LoggerFactory.getLogger(AuditLogService.class);

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;

    public AuditLogService(AuditLogRepository auditLogRepository, UserRepository userRepository) {
        this.auditLogRepository = auditLogRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public void recordForCurrentUser(Long targetUserId, String action, String details) {
        try {
            Long actorId = targetUserId;
            String email = null;
            String name = null;

            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.getPrincipal() instanceof AuthenticatedUser au) {
                actorId = au.id();
                email = au.email();
                name = au.name();
            } else if (actorId != null) {
                User u = userRepository.findById(actorId).orElse(null);
                if (u != null) {
                    email = u.getEmail();
                    name = u.getName();
                }
            }
            saveEntry(actorId, email, name, action, details);
        } catch (Exception ex) {
            log.warn("Falha ao gravar log de auditoria ({}): {}", action, ex.getMessage());
        }
    }

    @Transactional
    public void record(Long userId, String userEmail, String userName, String action, String details) {
        try {
            saveEntry(userId, userEmail, userName, action, details);
        } catch (Exception ex) {
            log.warn("Falha ao gravar log de auditoria ({}): {}", action, ex.getMessage());
        }
    }

    private void saveEntry(Long userId, String userEmail, String userName, String action, String details) {
        HttpServletRequest req = currentRequest();
        String ip = ClientIpResolver.resolveClientIp(req);
        String ua = req != null ? req.getHeader("User-Agent") : null;
        if (ua != null && ua.length() > 255) {
            ua = ua.substring(0, 255);
        }

        auditLogRepository.save(AuditLog.builder()
                .userId(userId)
                .userEmail(userEmail)
                .userName(userName)
                .action(action)
                .details(details)
                .ipAddress(ip)
                .userAgent(ua)
                .build());
    }

    private HttpServletRequest currentRequest() {
        var attrs = RequestContextHolder.getRequestAttributes();
        if (attrs instanceof ServletRequestAttributes sra) {
            return sra.getRequest();
        }
        return null;
    }
}
