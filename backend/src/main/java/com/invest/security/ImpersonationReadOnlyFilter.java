package com.invest.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

@Component
public class ImpersonationReadOnlyFilter extends OncePerRequestFilter {

    private static final Set<String> WRITE_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader(CurrentUserProvider.IMPERSONATE_HEADER);
        if (header != null && !header.isBlank()) {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth == null || !(auth.getPrincipal() instanceof AuthenticatedUser user)
                    || !"ADMIN".equalsIgnoreCase(user.role())) {
                writeForbidden(response, "Apenas administradores podem usar o modo espelho.");
                return;
            }

            String method = request.getMethod() != null ? request.getMethod().toUpperCase() : "";
            String uri = request.getRequestURI() != null ? request.getRequestURI() : "";
            boolean isAiChat = "POST".equals(method) && uri.endsWith("/ai/chat");
            if (WRITE_METHODS.contains(method) && !isAiChat) {
                writeForbidden(response, "Modo espelho é somente leitura.");
                return;
            }
        }
        filterChain.doFilter(request, response);
    }

    private void writeForbidden(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"status\":403,\"error\":\"Forbidden\",\"message\":\"" + message + "\"}");
    }
}
