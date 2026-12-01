package com.vandank.wallet.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.vandank.wallet.api.dto.ReconciliationReport;
import com.vandank.wallet.api.dto.WalletResponse;
import com.vandank.wallet.security.AuthenticatedUser;
import com.vandank.wallet.service.AccountService;
import com.vandank.wallet.service.LedgerQueryService;
import com.vandank.wallet.service.LedgerService;

/** The ledger's core promises, checked directly against the database. */
class LedgerInvariantIntegrationTest extends IntegrationTest {

    @Autowired
    AccountService accountService;
    @Autowired
    LedgerService ledgerService;
    @Autowired
    LedgerQueryService queryService;
    @Autowired
    JdbcTemplate jdbc;

    private UUID fundedWallet() {
        WalletResponse w = accountService.createAccount("inv-" + UUID.randomUUID() + "@example.com", "Inv", "password-123");
        ledgerService.deposit(w.walletId(), new BigDecimal("25"), "inv-" + UUID.randomUUID(),
                new AuthenticatedUser(w.userId(), false));
        return w.walletId();
    }

    @Test
    void totalDebitsEqualTotalCreditsAndBalancesSumToZero() {
        fundedWallet();
        assertThat(jdbc.queryForObject("""
                SELECT COALESCE(SUM(CASE direction WHEN 'DEBIT' THEN amount ELSE -amount END), 0)
                FROM ledger_entries""", BigDecimal.class)).isEqualByComparingTo("0");
        assertThat(jdbc.queryForObject("SELECT SUM(balance) FROM wallets", BigDecimal.class))
                .isEqualByComparingTo("0");
        assertThat(queryService.reconcile().healthy()).isTrue();
    }

    @Test
    void ledgerEntriesCannotBeUpdatedOrDeleted() {
        UUID wallet = fundedWallet();
        assertThatThrownBy(() -> jdbc.update("UPDATE ledger_entries SET amount = 1 WHERE wallet_id = ?", wallet))
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM ledger_entries WHERE wallet_id = ?", wallet))
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM transactions"))
                .hasMessageContaining("append-only");
    }

    /**
     * Simulates a bug (a balance changed without ledger entries) and checks reconciliation catches it.
     * {@code @Transactional} rolls the corruption back after the test, so other tests never see it.
     */
    @Test
    @Transactional
    void reconciliationDetectsACachedBalanceThatDriftedFromTheLedger() {
        UUID wallet = fundedWallet();
        jdbc.update("UPDATE wallets SET balance = balance + 1 WHERE id = ?", wallet);

        ReconciliationReport report = queryService.reconcile();

        assertThat(report.healthy()).isFalse();
        assertThat(report.driftedWallets()).singleElement().satisfies(d -> {
            assertThat(d.walletId()).isEqualTo(wallet);
            assertThat(d.cachedBalance()).isEqualByComparingTo("26");
            assertThat(d.ledgerBalance()).isEqualByComparingTo("25");
        });
    }

    @Test
    void databaseRejectsANegativeUserBalanceEvenIfTheAppHadABug() {
        UUID wallet = fundedWallet();
        assertThatThrownBy(() -> jdbc.update("UPDATE wallets SET balance = -1 WHERE id = ?", wallet))
                .hasMessageContaining("chk_wallet_balance");
    }
}
