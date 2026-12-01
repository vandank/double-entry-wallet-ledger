package com.vandank.wallet.ledger;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, UUID> {

    /** Both legs of one transaction (used to rebuild the response for an idempotent replay). */
    List<LedgerEntry> findByTransactionId(UUID transactionId);

    /**
     * A wallet's history, one page at a time. The entity graph fetches the parent transaction in
     * the same SQL (a join), so reading entry.getTransaction().getType() causes no N+1 queries.
     * Backed by the index idx_entries_wallet_created (wallet_id, created_at DESC).
     */
    @EntityGraph(attributePaths = "transaction")
    Page<LedgerEntry> findByWalletId(UUID walletId, Pageable pageable);

    // ---------------------------------------------------------------- reconciliation queries
    // Native SQL: these are aggregate reports over the whole ledger, which read most clearly as SQL.
    // Aliases are quoted so Postgres keeps their camelCase (unquoted names are folded to lowercase).

    interface LedgerTotals {
        BigDecimal getTotalDebits();
        BigDecimal getTotalCredits();
    }

    @Query(value = """
            SELECT COALESCE(SUM(amount) FILTER (WHERE direction = 'DEBIT'), 0)  AS "totalDebits",
                   COALESCE(SUM(amount) FILTER (WHERE direction = 'CREDIT'), 0) AS "totalCredits"
            FROM ledger_entries
            """, nativeQuery = true)
    LedgerTotals ledgerTotals();

    /** Transactions whose own debits and credits do not cancel out (should always be empty). */
    @Query(value = """
            SELECT transaction_id
            FROM ledger_entries
            GROUP BY transaction_id
            HAVING SUM(CASE direction WHEN 'DEBIT' THEN amount ELSE -amount END) <> 0
            """, nativeQuery = true)
    List<UUID> findUnbalancedTransactionIds();

    interface WalletDrift {
        UUID getWalletId();
        BigDecimal getCachedBalance();
        BigDecimal getLedgerBalance();
    }

    /** Wallets whose cached balance disagrees with the sum of their entries (should be empty). */
    @Query(value = """
            SELECT w.id      AS "walletId",
                   w.balance AS "cachedBalance",
                   COALESCE(SUM(CASE e.direction WHEN 'CREDIT' THEN e.amount ELSE -e.amount END), 0)
                             AS "ledgerBalance"
            FROM wallets w
            LEFT JOIN ledger_entries e ON e.wallet_id = w.id
            GROUP BY w.id, w.balance
            HAVING w.balance <>
                   COALESCE(SUM(CASE e.direction WHEN 'CREDIT' THEN e.amount ELSE -e.amount END), 0)
            """, nativeQuery = true)
    List<WalletDrift> findWalletsWhereCacheDiffersFromLedger();
}
