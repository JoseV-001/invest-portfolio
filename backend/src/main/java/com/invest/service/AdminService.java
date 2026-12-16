package com.invest.service;

import com.invest.domain.model.AuditLog;
import com.invest.domain.model.InviteCode;
import com.invest.domain.model.Portfolio;
import com.invest.domain.model.User;
import com.invest.dto.*;
import com.invest.repository.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class AdminService {

    private static final ZoneId BRT = ZoneId.of("America/Sao_Paulo");
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final PortfolioRepository portfolioRepository;
    private final TransactionRepository transactionRepository;
    private final CashFlowEntryRepository cashFlowEntryRepository;
    private final AuditLogRepository auditLogRepository;
    private final InviteCodeRepository inviteCodeRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;

    public AdminService(
            UserRepository userRepository,
            PortfolioRepository portfolioRepository,
            TransactionRepository transactionRepository,
            CashFlowEntryRepository cashFlowEntryRepository,
            AuditLogRepository auditLogRepository,
            InviteCodeRepository inviteCodeRepository,
            PasswordEncoder passwordEncoder,
            AuditLogService auditLogService) {
        this.userRepository = userRepository;
        this.portfolioRepository = portfolioRepository;
        this.transactionRepository = transactionRepository;
        this.cashFlowEntryRepository = cashFlowEntryRepository;
        this.auditLogRepository = auditLogRepository;
        this.inviteCodeRepository = inviteCodeRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public List<AdminUserSummaryDTO> listUsers() {
        String currentComp = YearMonth.now(BRT).toString();
        return userRepository.findAll().stream()
                .map(u -> {
                    int positionsCount = 0;
                    List<Portfolio> portfolios = portfolioRepository.findByOwnerIdOrderByIdAsc(u.getId());
                    for (Portfolio p : portfolios) {
                        positionsCount += (int) transactionRepository.findByPortfolioIdWithAssetAsc(p.getId())
                                .stream()
                                .map(tx -> tx.getAsset().getId())
                                .distinct()
                                .count();
                    }
                    int cashFlowCount = cashFlowEntryRepository
                            .findByUserIdAndCompetenceOrderByEntryDateDescIdDesc(u.getId(), currentComp)
                            .size();
                    AuditLog lastLogin = auditLogRepository
                            .findTopByUserIdAndActionOrderByCreatedAtDesc(u.getId(), "LOGIN_SUCCESS")
                            .orElse(null);

                    return new AdminUserSummaryDTO(
                            u.getId(),
                            u.getName(),
                            u.getEmail(),
                            u.getRole(),
                            Boolean.TRUE.equals(u.getMustChangePassword()),
                            u.getCreatedAt(),
                            positionsCount,
                            cashFlowCount,
                            lastLogin != null ? lastLogin.getCreatedAt() : null,
                            lastLogin != null ? lastLogin.getIpAddress() : null
                    );
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public AdminAuditLogPageDTO listLogs(Long userId, String action, String q, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(100, size));
        String normalizedAction = (action != null && !action.isBlank()) ? action.trim() : null;
        String normalizedQuery = (q != null && !q.isBlank()) ? "%" + q.trim().toLowerCase() + "%" : null;

        Page<AuditLog> result = auditLogRepository.searchLogs(
                userId, normalizedAction, normalizedQuery, PageRequest.of(safePage, safeSize));

        List<AuditLogDTO> items = result.getContent().stream()
                .map(a -> new AuditLogDTO(
                        a.getId(),
                        a.getUserId(),
                        a.getUserEmail(),
                        a.getUserName(),
                        a.getAction(),
                        a.getDetails(),
                        a.getIpAddress(),
                        a.getUserAgent(),
                        a.getCreatedAt()
                ))
                .toList();

        return new AdminAuditLogPageDTO(items, result.getTotalElements(), safePage, safeSize);
    }

    @Transactional
    public UserDTO startImpersonation(Long targetUserId) {
        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new IllegalArgumentException("Usuário alvo não encontrado: " + targetUserId));
        auditLogService.recordForCurrentUser(null, "ADMIN_MIRROR_START",
                String.format("Espelhamento iniciado para %s (%s, id=%d)", target.getName(), target.getEmail(), target.getId()));
        List<Portfolio> owned = portfolioRepository.findByOwnerIdOrderByIdAsc(target.getId());
        Long primaryPortfolioId = owned.isEmpty() ? null : owned.get(0).getId();
        return new UserDTO(
                target.getId(),
                target.getName(),
                target.getEmail(),
                target.getRole(),
                primaryPortfolioId,
                Boolean.TRUE.equals(target.getMustChangePassword())
        );
    }

    @Transactional(readOnly = true)
    public List<InviteCodeDTO> listInvites() {
        return inviteCodeRepository.findAllByOrderByCreatedAtDescIdDesc().stream()
                .map(this::mapInviteToDTO)
                .toList();
    }

    @Transactional
    public InviteCodeDTO createInvite(Long adminUserId, CreateInviteCodeRequestDTO request) {
        String code = "INVEST-" + randomAlphaNum(8);
        Instant expiresAt = (request != null && request.expiresInHours() != null)
                ? Instant.now().plus(request.expiresInHours(), ChronoUnit.HOURS)
                : null;
        String label = (request != null && request.label() != null && !request.label().isBlank())
                ? request.label().trim()
                : null;
        Integer maxUses = request != null ? request.maxUses() : null;

        InviteCode saved = inviteCodeRepository.save(InviteCode.builder()
                .code(code)
                .label(label)
                .maxUses(maxUses)
                .usedCount(0)
                .expiresAt(expiresAt)
                .active(true)
                .createdByUserId(adminUserId)
                .build());

        auditLogService.recordForCurrentUser(adminUserId, "INVITE_CREATED",
                String.format("Convite %s criado%s", code, label != null ? " (" + label + ")" : ""));
        return mapInviteToDTO(saved);
    }

    @Transactional
    public void deleteInvite(Long id) {
        InviteCode existing = inviteCodeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Código de convite não encontrado: " + id));
        inviteCodeRepository.deleteById(id);
        auditLogService.recordForCurrentUser(null, "INVITE_DELETED",
                "Convite removido: " + existing.getCode());
    }

    @Transactional
    public AdminResetPasswordResponseDTO resetUserPassword(Long targetUserId, AdminResetPasswordRequestDTO request) {
        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new IllegalArgumentException("Usuário não encontrado: " + targetUserId));
        String tempPassword = (request != null && request.temporaryPassword() != null && !request.temporaryPassword().isBlank())
                ? request.temporaryPassword().trim()
                : "Temp@" + randomAlphaNum(6);
        if (tempPassword.length() < 8) {
            throw new IllegalArgumentException("A senha temporária deve ter no mínimo 8 caracteres.");
        }

        target.setPasswordHash(passwordEncoder.encode(tempPassword));
        target.setMustChangePassword(true);
        userRepository.save(target);

        auditLogService.recordForCurrentUser(null, "ADMIN_PASSWORD_RESET",
                String.format("Senha temporária definida para %s (%s)", target.getName(), target.getEmail()));
        return new AdminResetPasswordResponseDTO(tempPassword);
    }

    private InviteCodeDTO mapInviteToDTO(InviteCode inv) {
        String status;
        if (!Boolean.TRUE.equals(inv.getActive())) {
            status = "REVOGADO";
        } else if (inv.getExpiresAt() != null && inv.getExpiresAt().isBefore(Instant.now())) {
            status = "EXPIRADO";
        } else if (inv.getMaxUses() != null && inv.getUsedCount() >= inv.getMaxUses()) {
            status = "ESGOTADO";
        } else {
            status = "ATIVO";
        }
        return new InviteCodeDTO(
                inv.getId(),
                inv.getCode(),
                inv.getLabel(),
                inv.getMaxUses(),
                inv.getUsedCount() != null ? inv.getUsedCount() : 0,
                inv.getExpiresAt(),
                Boolean.TRUE.equals(inv.getActive()),
                status,
                inv.getCreatedAt()
        );
    }

    private String randomAlphaNum(int len) {
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len; i++) {
            sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
        }
        return sb.toString();
    }
}
