package com.vandank.wallet.api;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.vandank.wallet.api.dto.TransactionResponse;
import com.vandank.wallet.api.dto.TransferRequest;
import com.vandank.wallet.security.AuthenticatedUser;
import com.vandank.wallet.service.LedgerService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Transfers", description = "Move money between two users")
@RestController
@RequestMapping("/api/transfers")
public class TransferController {

    private final LedgerService ledgerService;

    public TransferController(LedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TransactionResponse transfer(@RequestHeader("Idempotency-Key") @NotBlank @Size(max = 100) String idempotencyKey,
                                        @Valid @RequestBody TransferRequest request,
                                        @AuthenticationPrincipal Jwt jwt) {
        return ledgerService.transfer(request.fromWalletId(), request.toWalletId(), request.amount(),
                idempotencyKey, AuthenticatedUser.from(jwt));
    }
}
