package com.vandank.wallet.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.vandank.wallet.api.dto.TransactionResponse;
import com.vandank.wallet.exception.InsufficientFundsException;
import com.vandank.wallet.exception.WalletNotFoundException;
import com.vandank.wallet.ledger.TransactionType;
import com.vandank.wallet.security.AuthenticatedUser;
import com.vandank.wallet.security.SecurityConfig;
import com.vandank.wallet.service.AccountService;
import com.vandank.wallet.service.LedgerQueryService;
import com.vandank.wallet.service.LedgerService;

/**
 * Web-layer slice test: only Spring MVC + our security config + controllers + exception handler
 * are started (no database, no services: those are Mockito mocks). Fast, and it checks the HTTP
 * contract: status codes, validation, JSON shape, authentication and role rules.
 */
@WebMvcTest(controllers = {WalletController.class, AdminController.class})
@Import(SecurityConfig.class)
@ActiveProfiles("test")
class WalletControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    AccountService accountService;
    @MockitoBean
    LedgerService ledgerService;
    @MockitoBean
    LedgerQueryService queryService;
    @MockitoBean
    UserDetailsService userDetailsService;   // needed by SecurityConfig's AuthenticationManager

    private final UUID userId = UUID.randomUUID();
    private final UUID walletId = UUID.randomUUID();

    /** Simulates a request carrying a valid JWT, without signing a real token. */
    private RequestPostProcessor asUser() {
        return jwt().jwt(j -> j.subject(userId.toString()).claim("roles", List.of("USER")))
                .authorities(new SimpleGrantedAuthority("ROLE_USER"));
    }

    @Test
    void depositReturns201AndPassesTheCallerToTheService() throws Exception {
        when(ledgerService.deposit(eq(walletId), any(), eq("key-1"), any())).thenReturn(
                new TransactionResponse(UUID.randomUUID(), TransactionType.DEPOSIT, walletId, null,
                        new BigDecimal("100"), new BigDecimal("100"), Instant.now()));

        mvc.perform(post("/api/wallets/{id}/deposits", walletId).with(asUser())
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\": 100}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("DEPOSIT"))
                .andExpect(jsonPath("$.amount").value(100.00))
                .andExpect(jsonPath("$.balanceAfter").value(100.00));

        verify(ledgerService).deposit(walletId, new BigDecimal("100"), "key-1", new AuthenticatedUser(userId, false));
    }

    @Test
    void requestWithoutTokenIs401ProblemDetail() throws Exception {
        mvc.perform(post("/api/wallets/{id}/deposits", walletId)
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\": 100}"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(jsonPath("$.status").value(401));
        verifyNoInteractions(ledgerService);
    }

    @Test
    void invalidAmountIs400WithFieldErrors() throws Exception {
        mvc.perform(post("/api/wallets/{id}/deposits", walletId).with(asUser())
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\": -5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.amount").value("must be greater than 0"));
    }

    @Test
    void moreThanTwoDecimalsIs400() throws Exception {
        mvc.perform(post("/api/wallets/{id}/deposits", walletId).with(asUser())
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\": 1.005}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.amount").exists());
    }

    @Test
    void missingIdempotencyKeyIs400() throws Exception {
        mvc.perform(post("/api/wallets/{id}/deposits", walletId).with(asUser())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\": 5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Required header 'Idempotency-Key' is not present."));
    }

    @Test
    void insufficientFundsIs422() throws Exception {
        when(ledgerService.withdraw(any(), any(), any(), any()))
                .thenThrow(new InsufficientFundsException(walletId, BigDecimal.ONE, BigDecimal.TEN));

        mvc.perform(post("/api/wallets/{id}/withdrawals", walletId).with(asUser())
                        .header("Idempotency-Key", "key-2")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\": 10}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.title").value("Unprocessable Content"));
    }

    @Test
    void someoneElsesWalletIs404() throws Exception {
        when(accountService.getWallet(eq(walletId), any())).thenThrow(new WalletNotFoundException(walletId));

        mvc.perform(get("/api/wallets/{id}", walletId).with(asUser()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Wallet not found: " + walletId));
    }

    @Test
    void invalidUuidInPathIs400() throws Exception {
        mvc.perform(get("/api/wallets/not-a-uuid").with(asUser()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void pageSizeIsCapped() throws Exception {
        mvc.perform(get("/api/wallets/{id}/entries", walletId).param("size", "500").with(asUser()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.size").value("must be less than or equal to 100"));
    }

    @Test
    void regularUserCannotCallAdminEndpoints() throws Exception {
        mvc.perform(get("/api/admin/reconciliation").with(asUser()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
        verifyNoInteractions(queryService);
    }

    @Test
    void adminCanCallAdminEndpoints() throws Exception {
        mvc.perform(get("/api/admin/reconciliation")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk());
        verify(queryService).reconcile();
    }
}
