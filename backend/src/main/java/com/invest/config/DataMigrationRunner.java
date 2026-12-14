package com.invest.config;

import com.invest.domain.model.CashFlowEntry;
import com.invest.domain.model.DividendEntry;
import com.invest.domain.model.Portfolio;
import com.invest.domain.model.User;
import com.invest.repository.CashFlowEntryRepository;
import com.invest.repository.DividendEntryRepository;
import com.invest.repository.PortfolioRepository;
import com.invest.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
public class DataMigrationRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataMigrationRunner.class);

    private final UserRepository userRepository;
    private final PortfolioRepository portfolioRepository;
    private final CashFlowEntryRepository cashFlowEntryRepository;
    private final DividendEntryRepository dividendEntryRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminEmail;
    private final String adminPassword;

    public DataMigrationRunner(
            UserRepository userRepository,
            PortfolioRepository portfolioRepository,
            CashFlowEntryRepository cashFlowEntryRepository,
            DividendEntryRepository dividendEntryRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.security.admin-email:admin@invest.local}") String adminEmail,
            @Value("${app.security.admin-password:admin123}") String adminPassword) {
        this.userRepository = userRepository;
        this.portfolioRepository = portfolioRepository;
        this.cashFlowEntryRepository = cashFlowEntryRepository;
        this.dividendEntryRepository = dividendEntryRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminEmail = adminEmail.trim().toLowerCase();
        this.adminPassword = adminPassword;
    }

    @Override
    @Transactional
    public void run(String... args) {
        List<Portfolio> unownedPortfolios = portfolioRepository.findByOwnerIsNull();
        List<CashFlowEntry> unownedCashFlow = cashFlowEntryRepository.findByUserIsNull();
        List<DividendEntry> unownedDividends = dividendEntryRepository.findByUserIsNull();

        boolean hasUnownedData = !unownedPortfolios.isEmpty()
                || !unownedCashFlow.isEmpty()
                || !unownedDividends.isEmpty();

        User admin = userRepository.findByEmailIgnoreCase(adminEmail).orElse(null);
        if (admin == null && (hasUnownedData || userRepository.count() == 0)) {
            admin = userRepository.save(User.builder()
                    .name("Administrador")
                    .email(adminEmail)
                    .passwordHash(passwordEncoder.encode(adminPassword))
                    .role("ADMIN")
                    .build());
            log.info("Conta admin inicial criada para {}", adminEmail);
        } else if (admin != null && !"ADMIN".equalsIgnoreCase(admin.getRole())) {
            admin.setRole("ADMIN");
            admin = userRepository.save(admin);
            log.info("Role ADMIN garantida para {}", adminEmail);
        }

        if (admin == null || !hasUnownedData) {
            return;
        }

        for (Portfolio p : unownedPortfolios) {
            p.setOwner(admin);
        }
        portfolioRepository.saveAll(unownedPortfolios);

        for (CashFlowEntry c : unownedCashFlow) {
            c.setUser(admin);
        }
        cashFlowEntryRepository.saveAll(unownedCashFlow);

        for (DividendEntry d : unownedDividends) {
            d.setUser(admin);
        }
        dividendEntryRepository.saveAll(unownedDividends);

        log.info("Migração multi-usuário concluída: {} carteiras, {} lançamentos de fluxo e {} proventos vinculados ao admin.",
                unownedPortfolios.size(), unownedCashFlow.size(), unownedDividends.size());
    }
}
