package com.invest.service;

import com.invest.domain.model.AuditLog;
import com.invest.repository.AuditLogRepository;
import com.invest.repository.UserRepository;
import com.invest.security.AuthenticatedUser;
import com.invest.security.ClientIpResolver;
import com.invest.security.CurrentUserProvider;
import com.invest.security.ImpersonationReadOnlyFilter;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminAndAuditTest {

    @Mock
    private AuditLogRepository auditLogRepository;

    @Mock
    private UserRepository userRepository;

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void shouldResolveClientIpFromXForwardedForAndCloudflare() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("X-Forwarded-For", "203.0.113.9, 10.0.0.1");
        req.setRemoteAddr("172.18.0.1");
        assertThat(ClientIpResolver.resolveClientIp(req)).isEqualTo("203.0.113.9");

        req.addHeader("CF-Connecting-IP", "198.51.100.42");
        assertThat(ClientIpResolver.resolveClientIp(req)).isEqualTo("198.51.100.42");
    }

    @Test
    void shouldRecordAuditLogWithClientIp() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("X-Forwarded-For", "198.51.100.77");
        req.addHeader("User-Agent", "Mozilla/5.0 Test");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));

        AuditLogService service = new AuditLogService(auditLogRepository, userRepository);
        service.record(1L, "admin@invest.local", "Admin", "LOGIN_SUCCESS", "Login OK");

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        assertThat(captor.getValue().getAction()).isEqualTo("LOGIN_SUCCESS");
        assertThat(captor.getValue().getIpAddress()).isEqualTo("198.51.100.77");
    }

    @Test
    void shouldEnforceReadOnlyInMirrorModeForAdminAndBlockNonAdmin() throws Exception {
        ImpersonationReadOnlyFilter filter = new ImpersonationReadOnlyFilter();

        // Non-admin sending X-Impersonate-User-Id -> 403
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        new AuthenticatedUser(2L, "u@test.com", "User", "USER"), null, List.of()));
        MockHttpServletRequest userReq = new MockHttpServletRequest("GET", "/api/v1/portfolios/1/summary");
        userReq.addHeader(CurrentUserProvider.IMPERSONATE_HEADER, "1");
        MockHttpServletResponse userRes = new MockHttpServletResponse();
        filter.doFilter(userReq, userRes, mock(FilterChain.class));
        assertThat(userRes.getStatus()).isEqualTo(403);

        // Admin sending POST write -> 403
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        new AuthenticatedUser(1L, "admin@test.com", "Admin", "ADMIN"), null, List.of()));
        MockHttpServletRequest adminWrite = new MockHttpServletRequest("POST", "/api/v1/cash-flow");
        adminWrite.addHeader(CurrentUserProvider.IMPERSONATE_HEADER, "2");
        MockHttpServletResponse adminWriteRes = new MockHttpServletResponse();
        filter.doFilter(adminWrite, adminWriteRes, mock(FilterChain.class));
        assertThat(adminWriteRes.getStatus()).isEqualTo(403);

        // Admin sending POST /api/v1/ai/chat -> allowed
        MockHttpServletRequest aiChat = new MockHttpServletRequest("POST", "/api/v1/ai/chat");
        aiChat.addHeader(CurrentUserProvider.IMPERSONATE_HEADER, "2");
        MockHttpServletResponse aiChatRes = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        filter.doFilter(aiChat, aiChatRes, chain);
        verify(chain).doFilter(aiChat, aiChatRes);

        // CurrentUserProvider returns target userId for ADMIN, rejects USER
        when(userRepository.existsById(2L)).thenReturn(true);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(aiChat));
        CurrentUserProvider provider = new CurrentUserProvider(userRepository);
        assertThat(provider.getCurrentUserId()).isEqualTo(2L);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        new AuthenticatedUser(3L, "other@test.com", "Other", "USER"), null, List.of()));
        assertThatThrownBy(provider::getCurrentUserId).isInstanceOf(SecurityException.class);
    }
}
