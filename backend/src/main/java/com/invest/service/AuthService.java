package com.invest.service;

import com.invest.domain.enums.CurrencyType;
import com.invest.domain.model.Portfolio;
import com.invest.domain.model.User;
import com.invest.dto.AuthLoginRequestDTO;
import com.invest.dto.AuthRegisterRequestDTO;
import com.invest.dto.AuthResponseDTO;
import com.invest.dto.UserDTO;
import com.invest.repository.PortfolioRepository;
import com.invest.repository.UserRepository;
import com.invest.security.JwtService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PortfolioRepository portfolioRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final String inviteCode;
    private AuditLogService auditLogService;

    public AuthService(
            UserRepository userRepository,
            PortfolioRepository portfolioRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            @Value("${app.security.invite-code:}") String inviteCode) {
        this.userRepository = userRepository;
        this.portfolioRepository = portfolioRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.inviteCode = inviteCode != null ? inviteCode.trim() : "";
    }

    @Autowired(required = false)
    public void setAuditLogService(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    @Transactional
    public AuthResponseDTO register(AuthRegisterRequestDTO request) {
        if (inviteCode.isBlank()) {
            throw new IllegalStateException("Cadastro desabilitado: APP_INVITE_CODE não configurado no servidor.");
        }
        String suppliedCode = request.inviteCode() != null ? request.inviteCode().trim() : "";
        if (!MessageDigest.isEqual(
                inviteCode.getBytes(StandardCharsets.UTF_8),
                suppliedCode.getBytes(StandardCharsets.UTF_8))) {
            throw new IllegalArgumentException("Código de convite inválido.");
        }

        String normalizedEmail = request.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new IllegalArgumentException("Já existe uma conta cadastrada com este e-mail.");
        }

        User user = User.builder()
                .name(request.name().trim())
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(request.password()))
                .role("USER")
                .build();
        user = userRepository.save(user);

        Portfolio defaultPortfolio = Portfolio.builder()
                .userId(UUID.randomUUID())
                .owner(user)
                .name("Minha Carteira")
                .description("Carteira consolidada pessoal")
                .baseCurrency(CurrencyType.BRL)
                .build();
        portfolioRepository.save(defaultPortfolio);

        String token = jwtService.generateToken(user);
        if (auditLogService != null) {
            auditLogService.record(user.getId(), user.getEmail(), user.getName(), "REGISTER",
                    "Nova conta criada com código de convite.");
        }
        return new AuthResponseDTO(token, mapToDTO(user));
    }

    @Transactional
    public AuthResponseDTO login(AuthLoginRequestDTO request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail).orElse(null);

        if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            if (auditLogService != null) {
                auditLogService.record(user != null ? user.getId() : null, normalizedEmail,
                        user != null ? user.getName() : null, "LOGIN_FAILED",
                        "Tentativa de login com credenciais inválidas.");
            }
            throw new IllegalArgumentException("E-mail ou senha inválidos.");
        }

        if (auditLogService != null) {
            auditLogService.record(user.getId(), user.getEmail(), user.getName(), "LOGIN_SUCCESS",
                    "Login realizado com sucesso.");
        }
        String token = jwtService.generateToken(user);
        return new AuthResponseDTO(token, mapToDTO(user));
    }

    @Transactional
    public UserDTO getUserById(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Usuário não encontrado."));
        return mapToDTO(user);
    }

    private UserDTO mapToDTO(User user) {
        List<Portfolio> owned = portfolioRepository.findByOwnerIdOrderByIdAsc(user.getId());
        Portfolio primary;
        if (owned.isEmpty()) {
            primary = portfolioRepository.save(Portfolio.builder()
                    .userId(UUID.randomUUID())
                    .owner(user)
                    .name("Minha Carteira")
                    .description("Carteira consolidada pessoal")
                    .baseCurrency(CurrencyType.BRL)
                    .build());
        } else {
            primary = owned.get(0);
        }
        return new UserDTO(user.getId(), user.getName(), user.getEmail(), user.getRole(), primary.getId());
    }
}
