package com.vandank.wallet.api;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.vandank.wallet.api.dto.AdminWalletResponse;
import com.vandank.wallet.api.dto.LedgerEntryResponse;
import com.vandank.wallet.api.dto.PageResponse;
import com.vandank.wallet.api.dto.ReconciliationReport;
import com.vandank.wallet.service.LedgerQueryService;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import io.swagger.v3.oas.annotations.tags.Tag;

/** Operator endpoints. Restricted to the ADMIN role from Phase 4 (security) onwards. */
@Tag(name = "Admin", description = "Operator views and ledger reconciliation (ADMIN role)")
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final LedgerQueryService queryService;

    public AdminController(LedgerQueryService queryService) {
        this.queryService = queryService;
    }

    /** Checks that debits == credits, all balances sum to 0 and cached balances match the ledger. */
    @GetMapping("/reconciliation")
    public ReconciliationReport reconcile() {
        return queryService.reconcile();
    }

    @GetMapping("/wallets")
    public PageResponse<AdminWalletResponse> wallets(@RequestParam(defaultValue = "0") @Min(0) int page,
                                                     @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return queryService.allWallets(page, size);
    }

    /** Statement of any wallet, including the SYSTEM wallet. */
    @GetMapping("/wallets/{walletId}/entries")
    public PageResponse<LedgerEntryResponse> entries(@PathVariable UUID walletId,
                                                     @RequestParam(defaultValue = "0") @Min(0) int page,
                                                     @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return queryService.historyAnyWallet(walletId, page, size);
    }
}
