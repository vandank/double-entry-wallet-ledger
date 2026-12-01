package com.example.demo.api;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.demo.api.dto.DepositRequest;
import com.example.demo.api.dto.TransactionResponse;
import com.example.demo.api.dto.WalletResponse;
import com.example.demo.service.AccountService;
import com.example.demo.service.LedgerService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/wallets")
public class WalletController {

    private final AccountService accountService;
    private final LedgerService ledgerService;

    public WalletController(AccountService accountService, LedgerService ledgerService) {
        this.accountService = accountService;
        this.ledgerService = ledgerService;
    }

    @GetMapping("/{walletId}")
    public WalletResponse get(@PathVariable UUID walletId) {
        return accountService.getWallet(walletId);
    }

    @PostMapping("/{walletId}/deposits")
    @ResponseStatus(HttpStatus.CREATED)
    public TransactionResponse deposit(@PathVariable UUID walletId,
                                       @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 100) String idempotencyKey,
                                       @Valid @RequestBody DepositRequest request) {
        return ledgerService.deposit(walletId, request.amount(), idempotencyKey);
    }
}