package com.example.demo.api.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record TransactionResponse(
        UUID transactionId,
        UUID walletId,
        BigDecimal amount,
        BigDecimal balanceAfter) {

    // Compact constructor: runs on every `new TransactionResponse(...)`, so the scale is always 2.
    public TransactionResponse {
        amount = Money.forApi(amount);
        balanceAfter = Money.forApi(balanceAfter);
    }
}
