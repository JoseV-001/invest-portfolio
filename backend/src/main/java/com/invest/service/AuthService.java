package com.invest.service;

import com.invest.domain.enums.CurrencyType;
import com.invest.domain.model.InviteCode;
import com.invest.domain.model.Portfolio;
import com.invest.domain.model.User;
import com.invest.dto.AuthLoginRequestDTO;
import com.invest.dto.AuthRegisterRequestDTO;
import com.invest.dto.AuthResponseDTO;
import com.invest.dto.ChangePasswordRequestDTO;
import com.invest.dto.UserDTO;
import com.invest.repository.InviteCodeRepository;
import com.invest.repository.PortfolioRepository;
import com.invest.repository.UserRepository;
import com.invest.security.JwtService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PortfolioRepository portfolioRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final String fallbackInviteCode;
    private AuditLogService auditLogService;
    private InviteCodeRepository inviteCodeRepository;

    public AuthService(
            UserRepository userRepository,
            PortfolioRepository portfolioRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            @Value("${app.security.invite-code:}") String fallbackInviteCode) {
        this.userRepository = userRepository;
        this.portfolioRepository = portfolioRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.fallbackInviteCode = fallbackInviteCode != null ? fallbackInviteCode.trim() : "";
    }

    @Autowired(required = false)
    public void setAuditLogService(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    @Autowired(required = false)
    public void setInviteCodeRepository(InviteCodeRepository inviteCodeRepository) {
        this.inviteCodeRepository = inviteCodeRepository;
    }

    @Transactional
    public AuthResponseDTO register(AuthRegisterRequestDTO request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        String suppliedCode = request.inviteCode() != null ? request.inviteCode().trim() : "";

        InviteCode matchedDbInvite = null;
        if (inviteCodeRepository != null && !suppliedCode.isEmpty()) {
            matchedDbInvite = inviteCodeRepository.findByCodeIgnoreCase(suppliedCode).orElse(null);
        }

        boolean validInvite = false;
        if (matchedDbInvite != null) {
            boolean notExpired = matchedDbInvite.getExpiresAt() == null
                    || matchedDbInvite.getExpiresAt().isAfter(Instant.now());
            boolean hasRemainingUses = matchedDbInvite.getMaxUses() == null
                    || matchedDbInvite.getUsedCount() < matchedDbInvite.getMaxUses();
            if (Boolean.TRUE.equals(matchedDbInvite.getActive()) && notExpired && hasRemainingUses) {
                validInvite = true;
            }
        } else if (!fallbackInviteCode.isBlank()) {
            validInvite = MessageDigest.isEqual(
                    fallbackInviteCode.getBytes(StandardCharsets.UTF_8),
                    suppliedCode.getBytes(StandardCharsets.UTF_8));
        }

        if (!validInvite) {
            if (auditLogService != null) {
                auditLogService.record(null, normalizedEmail, request.name(), "REGISTER_FAILED",
                        "Código de convite inválido, expirado ou já utilizado.");
            }
            throw new IllegalArgumentException("Código de convite inválido, expirado ou já utilizado.");
        }

        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            if (auditLogService != null) {
                auditLogService.record(null, normalizedEmail, request.name(), "REGISTER_FAILED",
                        "Tentativa de cadastro com e-mail já existente.");
            }
            throw new IllegalArgumentException("Já existe uma conta cadastrada com este e-mail.");
        }

        User user = User.builder()
                .name(request.name().trim())
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(request.password()))
                .role("USER")
                .mustChangePassword(false)
                .build();
        user = userRepository.save(user);

        if (matchedDbInvite != null && inviteCodeRepository != null) {
            matchedDbInvite.setUsedCount(matchedDbInvite.getUsedCount() + 1);
            inviteCodeRepository.save(matchedDbInvite);
        }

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
            String reason = user == null ? "E-mail não cadastrado." : "Senha incorreta.";
            if (auditLogService != null) {
                auditLogService.record(user != null ? user.getId() : null, normalizedEmail,
                        user != null ? user.getName() : null, "LOGIN_FAILED", reason);
            }
            throw new BadCredentialsException("E-mail ou senha inválidos.");
        }

        if (auditLogService != null) {
            auditLogService.record(user.getId(), user.getEmail(), user.getName(), "LOGIN_SUCCESS",
                    "Login realizado com sucesso.");
        }
        String token = jwtService.generateToken(user);
        return new AuthResponseDTO(token, mapToDTO(user));
    }

    @Transactional
    public UserDTO changePassword(Long userId, ChangePasswordRequestDTO request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Usuário não encontrado."));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new IllegalArgumentException("Senha atual incorreta.");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setMustChangePassword(false);
        user = userRepository.save(user);

        if (auditLogService != null) {
            auditLogService.record(user.getId(), user.getEmail(), user.getName(), "PASSWORD_CHANGED",
                    "Senha alterada pelo próprio usuário.");
        }
        return mapToDTO(user);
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
        return new UserDTO(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                primary.getId(),
                Boolean.TRUE.equals(user.getMustChangePassword())
        );
    }
}
