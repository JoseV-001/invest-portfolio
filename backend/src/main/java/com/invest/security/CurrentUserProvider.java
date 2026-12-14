package com.invest.security;

import com.invest.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Component
public class CurrentUserProvider {

    public static final String IMPERSONATE_HEADER = "X-Impersonate-User-Id";

    private UserRepository userRepository;

    public CurrentUserProvider() {}

    @Autowired
    public CurrentUserProvider(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public Long getCurrentUserId() {
        AuthenticatedUser user = getCurrentUser();
        HttpServletRequest req = currentRequest();
        if (req != null) {
            String header = req.getHeader(IMPERSONATE_HEADER);
            if (header != null && !header.isBlank()) {
                if (!"ADMIN".equalsIgnoreCase(user.role())) {
                    throw new SecurityException("Apenas administradores podem usar o modo espelho.");
                }
                Long targetId;
                try {
                    targetId = Long.parseLong(header.trim());
                } catch (NumberFormatException ex) {
                    throw new IllegalArgumentException("Header X-Impersonate-User-Id inválido.");
                }
                if (userRepository != null && !userRepository.existsById(targetId)) {
                    throw new IllegalArgumentException("Usuário espelhado não encontrado.");
                }
                return targetId;
            }
        }
        return user.id();
    }

    public AuthenticatedUser getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthenticatedUser user) {
            return user;
        }
        throw new SecurityException("Usuário não autenticado.");
    }

    private HttpServletRequest currentRequest() {
        var attrs = RequestContextHolder.getRequestAttributes();
        if (attrs instanceof ServletRequestAttributes sra) {
            return sra.getRequest();
        }
        return null;
    }
}
