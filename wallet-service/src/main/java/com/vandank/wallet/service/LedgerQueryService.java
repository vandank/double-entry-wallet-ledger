package com.vandank.wallet.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.vandank.wallet.api.dto.AdminWalletResponse;
import com.vandank.wallet.api.dto.LedgerEntryResponse;
import com.vandank.wallet.api.dto.PageResponse;
import com.vandank.wallet.api.dto.ReconciliationReport;
import com.vandank.wallet.exception.WalletNotFoundException;
import com.vandank.wallet.ledger.LedgerEntryRepository;
import com.vandank.wallet.ledger.LedgerEntryRepository.LedgerTotals;
import com.vandank.wallet.security.AuthenticatedUser;
import com.vandank.wallet.wallet.WalletRepository;
import com.vandank.wallet.wallet.WalletType;

/** Read-only views of the ledger: wallet statements, admin listings and reconciliation. */
@Service
@Transactional(readOnly = true)
public class LedgerQueryService {

    /** Newest first; id breaks ties so paging is stable when two entries share a timestamp. */
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private final WalletRepository walletRepository;
    private final LedgerEntryRepository entryRepository;
    private final WalletAccessPolicy access;

    public LedgerQueryService(WalletRepository walletRepository, LedgerEntryRepository entryRepository,
                              WalletAccessPolicy access) {
        this.walletRepository = walletRepository;
        this.entryRepository = entryRepository;
        this.access = access;
    }

    /** Statement of a USER wallet (owner or admin). */
    public PageResponse<LedgerEntryResponse> history(UUID walletId, int page, int size, AuthenticatedUser caller) {
        access.requireOwnerOrAdmin(walletId, caller);
        if (!walletRepository.existsByIdAndType(walletId, WalletType.USER)) {
            throw new WalletNotFoundException(walletId);
        }
        return entries(walletId, page, size);
    }

    /** Statement of any wallet, SYSTEM included (admin only). */
    public PageResponse<LedgerEntryResponse> historyAnyWallet(UUID walletId, int page, int size) {
        if (!walletRepository.existsById(walletId)) {
            throw new WalletNotFoundException(walletId);
        }
        return entries(walletId, page, size);
    }

    public PageResponse<AdminWalletResponse> allWallets(int page, int size) {
        return PageResponse.from(
                walletRepository.findAll(PageRequest.of(page, size, Sort.by("createdAt", "id"))),
                AdminWalletResponse::from);
    }

    /**
     * Checks the ledger's invariants.
     *
     * REPEATABLE_READ makes Postgres answer all four queries from ONE snapshot. Under the default
     * READ_COMMITTED, each query would see a slightly different moment, and a transfer committing
     * between two queries could produce a false "unhealthy" report.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ReconciliationReport reconcile() {
        LedgerTotals totals = entryRepository.ledgerTotals();
        BigDecimal walletSum = walletRepository.sumOfAllBalances();
        List<UUID> unbalanced = entryRepository.findUnbalancedTransactionIds();
        List<ReconciliationReport.WalletDrift> drifted = entryRepository.findWalletsWhereCacheDiffersFromLedger()
                .stream()
                .map(d -> new ReconciliationReport.WalletDrift(d.getWalletId(), d.getCachedBalance(), d.getLedgerBalance()))
                .toList();

        boolean healthy = totals.getTotalDebits().compareTo(totals.getTotalCredits()) == 0
                && walletSum.signum() == 0
                && unbalanced.isEmpty()
                && drifted.isEmpty();

        return new ReconciliationReport(healthy, totals.getTotalDebits(), totals.getTotalCredits(),
                walletSum, unbalanced, drifted, Instant.now());
    }

    private PageResponse<LedgerEntryResponse> entries(UUID walletId, int page, int size) {
        return PageResponse.from(
                entryRepository.findByWalletId(walletId, PageRequest.of(page, size, NEWEST_FIRST)),
                LedgerEntryResponse::from);
    }
}
