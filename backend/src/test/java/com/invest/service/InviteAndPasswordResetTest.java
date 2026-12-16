package com.invest.service;

import com.invest.controller.GlobalExceptionHandler;
import com.invest.domain.model.InviteCode;
import com.invest.domain.model.Portfolio;
import com.invest.domain.model.User;
import com.invest.dto.*;
import com.invest.repository.*;
import com.invest.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InviteAndPasswordResetTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PortfolioRepository portfolioRepository;
    @Mock
    private TransactionRepository transactionRepository;
    @Mock
    private CashFlowEntryRepository cashFlowEntryRepository;
    @Mock
    private AuditLogRepository auditLogRepository;
    @Mock
    private InviteCodeRepository inviteCodeRepository;
    @Mock
    private AuditLogService auditLogService;

    private PasswordEncoder passwordEncoder;
    private AuthService authService;
    private AdminService adminService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        JwtService jwtService = new JwtService("test-secret-with-at-least-32-characters-long", 3600_000L);
        authService = new AuthService(userRepository, portfolioRepository, passwordEncoder, jwtService, "");
        authService.setInviteCodeRepository(inviteCodeRepository);
        authService.setAuditLogService(auditLogService);
        adminService = new AdminService(
                userRepository, portfolioRepository, transactionRepository,
                cashFlowEntryRepository, auditLogRepository, inviteCodeRepository,
                passwordEncoder, auditLogService);
    }

    @Test
    void shouldCreateExpireAndDeleteInviteCode() {
        when(inviteCodeRepository.save(any(InviteCode.class))).thenAnswer(inv -> {
            InviteCode c = inv.getArgument(0);
            c.setId(5L);
            return c;
        });

        InviteCodeDTO created = adminService.createInvite(1L, new CreateInviteCodeRequestDTO("Jorge", 24, 1));
        assertThat(created.code()).startsWith("INVEST-");
        assertThat(created.status()).isEqualTo("ATIVO");
        assertThat(created.maxUses()).isEqualTo(1);

        InviteCode expired = InviteCode.builder()
                .id(6L).code("INVEST-OLD12345").active(true).usedCount(0)
                .expiresAt(Instant.now().minus(1, ChronoUnit.HOURS)).build();
        when(inviteCodeRepository.findByCodeIgnoreCase("INVEST-OLD12345")).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> authService.register(
                new AuthRegisterRequestDTO("Jorge", "jorge@test.com", "SenhaForte123", "INVEST-OLD12345")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("expirado");

        when(inviteCodeRepository.findById(5L)).thenReturn(Optional.of(
                InviteCode.builder().id(5L).code(created.code()).build()));
        adminService.deleteInvite(5L);
        verify(inviteCodeRepository).deleteById(5L);
    }

    @Test
    void shouldResetPasswordForcingChangeAndClearFlagOnChangePassword() {
        User user = User.builder()
                .id(20L).name("Jorge").email("jorge@test.com")
                .passwordHash(passwordEncoder.encode("Antiga1234"))
                .role("USER").mustChangePassword(false).build();
        Portfolio p = Portfolio.builder().id(2L).userId(UUID.randomUUID()).owner(user).name("Minha Carteira").build();

        when(userRepository.findById(20L)).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(portfolioRepository.findByOwnerIdOrderByIdAsc(20L)).thenReturn(List.of(p));

        AdminResetPasswordResponseDTO reset = adminService.resetUserPassword(20L, new AdminResetPasswordRequestDTO(null));
        assertThat(reset.temporaryPassword()).startsWith("Temp@");
        assertThat(user.getMustChangePassword()).isTrue();

        UserDTO changed = authService.changePassword(20L,
                new ChangePasswordRequestDTO(reset.temporaryPassword(), "NovaSenha123"));
        assertThat(changed.mustChangePassword()).isFalse();
        assertThat(passwordEncoder.matches("NovaSenha123", user.getPasswordHash())).isTrue();
    }

    @Test
    void shouldReturnUtf8JsonOnValidationError() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        var res = handler.handleIllegalArgument(new IllegalArgumentException("E-mail inválido. Informe nome@gmail.com."));
        assertThat(res.getStatusCode().value()).isEqualTo(400);
        assertThat(res.getHeaders().getContentType().toString()).contains("UTF-8");
        assertThat(res.getBody().get("message")).contains("E-mail inválido");
    }
}
