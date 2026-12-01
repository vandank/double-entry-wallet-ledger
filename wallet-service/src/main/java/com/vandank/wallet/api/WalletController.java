package com.vandank.wallet.api;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.vandank.wallet.api.dto.AmountRequest;
import com.vandank.wallet.api.dto.LedgerEntryResponse;
import com.vandank.wallet.api.dto.PageResponse;
import com.vandank.wallet.api.dto.TransactionResponse;
import com.vandank.wallet.api.dto.WalletResponse;
import com.vandank.wallet.security.AuthenticatedUser;
import com.vandank.wallet.service.AccountService;
import com.vandank.wallet.service.LedgerQueryService;
import com.vandank.wallet.service.LedgerService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Wallets", description = "Balances, deposits, withdrawals and statements of your own wallet")
@RestController
@RequestMapping("/api/wallets")
public class WalletController {

    private final AccountService accountService;
    private final LedgerService ledgerService;
    private final LedgerQueryService queryService;

    public WalletController(AccountService accountService, LedgerService ledgerService,
                            LedgerQueryService queryService) {
        this.accountService = accountService;
        this.ledgerService = ledgerService;
        this.queryService = queryService;
    }

    @GetMapping("/{walletId}")
    public WalletResponse get(@PathVariable UUID walletId, @AuthenticationPrincipal Jwt jwt) {
        return accountService.getWallet(walletId, AuthenticatedUser.from(jwt));
    }

    @PostMapping("/{walletId}/deposits")
    @ResponseStatus(HttpStatus.CREATED)
    public TransactionResponse deposit(@PathVariable UUID walletId,
                                       @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 100) String idempotencyKey,
                                       @Valid @RequestBody AmountRequest request,
                                       @AuthenticationPrincipal Jwt jwt) {
        return ledgerService.deposit(walletId, request.amount(), idempotencyKey, AuthenticatedUser.from(jwt));
    }

    @PostMapping("/{walletId}/withdrawals")
    @ResponseStatus(HttpStatus.CREATED)
    public TransactionResponse withdraw(@PathVariable UUID walletId,
                                        @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 100) String idempotencyKey,
                                        @Valid @RequestBody AmountRequest request,
                                        @AuthenticationPrincipal Jwt jwt) {
        return ledgerService.withdraw(walletId, request.amount(), idempotencyKey, AuthenticatedUser.from(jwt));
    }

    /** Wallet statement, newest first: GET /api/wallets/{id}/entries?page=0&size=20 */
    @GetMapping("/{walletId}/entries")
    public PageResponse<LedgerEntryResponse> entries(@PathVariable UUID walletId,
                                                     @RequestParam(defaultValue = "0") @Min(0) int page,
                                                     @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
                                                     @AuthenticationPrincipal Jwt jwt) {
        return queryService.history(walletId, page, size, AuthenticatedUser.from(jwt));
    }
}
