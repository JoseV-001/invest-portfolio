package com.invest.service;

import com.invest.domain.model.AuditLog;
import com.invest.domain.model.Portfolio;
import com.invest.domain.model.User;
import com.invest.dto.AdminAuditLogPageDTO;
import com.invest.dto.AdminUserSummaryDTO;
import com.invest.dto.AuditLogDTO;
import com.invest.dto.UserDTO;
import com.invest.repository.AuditLogRepository;
import com.invest.repository.CashFlowEntryRepository;
import com.invest.repository.PortfolioRepository;
import com.invest.repository.TransactionRepository;
import com.invest.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;

@Service
public class AdminService {

    private static final ZoneId BRT = ZoneId.of("America/Sao_Paulo");

    private final UserRepository userRepository;
    private final PortfolioRepository portfolioRepository;
    private final TransactionRepository transactionRepository;
    private final CashFlowEntryRepository cashFlowEntryRepository;
    private final AuditLogRepository auditLogRepository;
    private final AuditLogService auditLogService;

    public AdminService(
            UserRepository userRepository,
            PortfolioRepository portfolioRepository,
            TransactionRepository transactionRepository,
            CashFlowEntryRepository cashFlowEntryRepository,
            AuditLogRepository auditLogRepository,
            AuditLogService auditLogService) {
        this.userRepository = userRepository;
        this.portfolioRepository = portfolioRepository;
        this.transactionRepository = transactionRepository;
        this.cashFlowEntryRepository = cashFlowEntryRepository;
        this.auditLogRepository = auditLogRepository;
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
        return new UserDTO(target.getId(), target.getName(), target.getEmail(), target.getRole(), primaryPortfolioId);
    }
}
