package com.vandank.wallet.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Result of checking the ledger's invariants.
 *
 * @param healthy                true only if every check below passed
 * @param totalDebits            sum of all DEBIT entries
 * @param totalCredits           sum of all CREDIT entries (must equal totalDebits)
 * @param sumOfWalletBalances    sum of every cached wallet balance, SYSTEM included (must be 0)
 * @param unbalancedTransactions transactions whose own legs don't cancel out (must be empty)
 * @param driftedWallets         wallets whose cached balance != ledger balance (must be empty)
 */
public record ReconciliationReport(
        boolean healthy,
        BigDecimal totalDebits,
        BigDecimal totalCredits,
        BigDecimal sumOfWalletBalances,
        List<UUID> unbalancedTransactions,
        List<WalletDrift> driftedWallets,
        Instant checkedAt) {

    public ReconciliationReport {
        totalDebits = Money.forApi(totalDebits);
        totalCredits = Money.forApi(totalCredits);
        sumOfWalletBalances = Money.forApi(sumOfWalletBalances);
    }

    // Drift values are shown unrounded (scale 4) on purpose: an auditor must see the exact numbers.
    public record WalletDrift(UUID walletId, BigDecimal cachedBalance, BigDecimal ledgerBalance) {
    }
}
