package com.vandank.wallet.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

import com.vandank.wallet.ledger.TransactionType;

/**
 * A SHA-256 "fingerprint" of what a money-moving request asked for.
 *
 * Stored with the transaction, it lets us tell an honest retry (same key, same payload: replay
 * the original result) from a client bug (same key, different payload: reject with 422).
 * The amount is normalised to scale 2 so that 100, 100.0 and 100.00 count as the same request.
 */
final class RequestFingerprint {

    private RequestFingerprint() {
    }

    static String deposit(UUID walletId, BigDecimal amount) {
        return of(TransactionType.DEPOSIT, walletId, null, amount);
    }

    static String withdrawal(UUID walletId, BigDecimal amount) {
        return of(TransactionType.WITHDRAWAL, walletId, null, amount);
    }

    static String transfer(UUID fromWalletId, UUID toWalletId, BigDecimal amount) {
        return of(TransactionType.TRANSFER, fromWalletId, toWalletId, amount);
    }

    private static String of(TransactionType type, UUID wallet, UUID counterparty, BigDecimal amount) {
        String canonical = type + "|" + wallet + "|" + counterparty + "|"
                + amount.setScale(2, RoundingMode.HALF_EVEN).toPlainString();
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available in the JDK", e);
        }
    }
}
