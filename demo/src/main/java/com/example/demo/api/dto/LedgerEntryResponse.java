package com.example.demo.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.example.demo.ledger.EntryDirection;
import com.example.demo.ledger.LedgerEntry;
import com.example.demo.ledger.TransactionType;

/** One line of a wallet statement. */
public record LedgerEntryResponse(
        UUID entryId,
        UUID transactionId,
        TransactionType type,
        EntryDirection direction,
        BigDecimal amount,
        BigDecimal balanceAfter,
        Instant createdAt) {

    public LedgerEntryResponse {
        amount = Money.forApi(amount);
        balanceAfter = Money.forApi(balanceAfter);
    }

    public static LedgerEntryResponse from(LedgerEntry e) {
        return new LedgerEntryResponse(e.getId(), e.getTransaction().getId(), e.getTransaction().getType(),
                e.getDirection(), e.getAmount(), e.getBalanceAfter(), e.getCreatedAt());
    }
}
