package com.vandank.wallet.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.vandank.wallet.ledger.TransactionType;

/**
 * The result of a money movement, seen from the wallet that initiated it.
 *
 * @param walletId             deposit/withdrawal: the user's wallet; transfer: the sender
 * @param counterpartyWalletId transfer: the receiver; otherwise null
 * @param balanceAfter         balance of {@code walletId} after this transaction (the receiver's
 *                             balance is deliberately NOT exposed to the sender)
 */
public record TransactionResponse(
        UUID transactionId,
        TransactionType type,
        UUID walletId,
        UUID counterpartyWalletId,
        BigDecimal amount,
        BigDecimal balanceAfter,
        Instant createdAt) {

    // Compact constructor: runs on every `new TransactionResponse(...)`, so the scale is always 2.
    public TransactionResponse {
        amount = Money.forApi(amount);
        balanceAfter = Money.forApi(balanceAfter);
    }
}
