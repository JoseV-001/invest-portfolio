package com.invest.service;

import com.invest.domain.model.Portfolio;
import com.invest.domain.model.User;
import com.invest.dto.AuthLoginRequestDTO;
import com.invest.dto.AuthRegisterRequestDTO;
import com.invest.dto.AuthResponseDTO;
import com.invest.repository.PortfolioRepository;
import com.invest.repository.TransactionRepository;
import com.invest.repository.UserRepository;
import com.invest.security.AuthenticatedUser;
import com.invest.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthAndIsolationTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PortfolioRepository portfolioRepository;

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private QuoteService quoteService;

    @Mock
    private CurrencyService currencyService;

    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private AuthService authService;
    private PortfolioService portfolioService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        jwtService = new JwtService("test-secret-with-at-least-32-characters-long", 3600_000L);
        authService = new AuthService(userRepository, portfolioRepository, passwordEncoder, jwtService, "CONVITE-VIP");
        portfolioService = new PortfolioService(portfolioRepository, transactionRepository, quoteService, currencyService);
    }

    @Test
    void shouldRejectInvalidInviteCodeOnRegister() {
        AuthRegisterRequestDTO req = new AuthRegisterRequestDTO("João", "joao@test.com", "123456", "ERRADO");
        assertThatThrownBy(() -> authService.register(req))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("convite");
    }

    @Test
    void shouldRegisterWithValidInviteCodeAndLoginWithJwt() {
        when(userRepository.existsByEmailIgnoreCase("maria@test.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(10L);
            return u;
        });
        when(portfolioRepository.save(any(Portfolio.class))).thenAnswer(inv -> inv.getArgument(0));

        AuthResponseDTO reg = authService.register(
                new AuthRegisterRequestDTO("Maria", "maria@test.com", "segredo123", "CONVITE-VIP"));
        assertThat(reg.token()).isNotBlank();
        assertThat(reg.user().email()).isEqualTo("maria@test.com");

        AuthenticatedUser parsed = jwtService.parseToken(reg.token());
        assertThat(parsed).isNotNull();
        assertThat(parsed.id()).isEqualTo(10L);

        User stored = User.builder()
                .id(10L).name("Maria").email("maria@test.com")
                .passwordHash(passwordEncoder.encode("segredo123")).role("USER").build();
        when(userRepository.findByEmailIgnoreCase("maria@test.com")).thenReturn(Optional.of(stored));

        AuthResponseDTO logged = authService.login(new AuthLoginRequestDTO("maria@test.com", "segredo123"));
        assertThat(logged.token()).isNotBlank();

        Portfolio ownedPortfolio = Portfolio.builder().id(42L).userId(UUID.randomUUID()).name("Admin").build();
        when(userRepository.findById(10L)).thenReturn(Optional.of(stored));
        when(portfolioRepository.findByOwnerIdOrderByIdAsc(10L)).thenReturn(List.of(ownedPortfolio));
        assertThat(authService.getUserById(10L).portfolioId()).isEqualTo(42L);

        assertThatThrownBy(() -> authService.login(new AuthLoginRequestDTO("maria@test.com", "errada")))
                .isInstanceOf(org.springframework.security.authentication.BadCredentialsException.class);
    }

    @Test
    void shouldIsolatePortfoliosBetweenTwoDistinctUsers() {
        Portfolio user1Portfolio = Portfolio.builder().id(1L).userId(UUID.randomUUID()).name("User 1").build();
        Portfolio user2Portfolio = Portfolio.builder().id(2L).userId(UUID.randomUUID()).name("User 2").build();

        when(portfolioRepository.findByOwnerIdOrderByIdAsc(1L)).thenReturn(List.of(user1Portfolio));
        when(portfolioRepository.findByOwnerIdOrderByIdAsc(2L)).thenReturn(List.of(user2Portfolio));
        when(portfolioRepository.existsById(2L)).thenReturn(true);

        assertThat(portfolioService.resolvePortfolioIdForUser(2L, 1L)).isEqualTo(2L);
        assertThatThrownBy(() -> portfolioService.resolvePortfolioIdForUser(1L, 2L))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("Acesso negado");
    }
}
