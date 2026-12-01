package com.vandank.wallet.service;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.function.Supplier;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.vandank.wallet.api.dto.TransactionResponse;
import com.vandank.wallet.exception.SameWalletTransferException;
import com.vandank.wallet.ledger.LedgerTransaction;
import com.vandank.wallet.security.AuthenticatedUser;

/**
 * Entry point for money movements, used by the controllers.
 *
 * Deliberately NOT @Transactional. It calls {@link LedgerPostingService} (which is), so each
 * attempt runs in its own DB transaction. That lets it recover from the idempotency race:
 *
 * <pre>
 *  request A (key K) ──► no row for K ──► lock, post ──► INSERT K ──► COMMIT ✔
 *  request B (key K) ──► no row for K ──► waits for A's lock ...... ──► INSERT K ✖ unique violation
 *                                                                      │ (B's transaction is now dead)
 *                                     new transaction: read K's row ◄──┘ ──► return A's result
 * </pre>
 *
 * Once Postgres reports an error, the failed transaction can't run more queries, so the
 * recovery read MUST happen in a new transaction, which is why it lives in a separate bean
 * from the @Transactional code. (A call to this.someMethod() would skip Spring's proxy.)
 */
@Service
public class LedgerService {

    private final LedgerPostingService posting;
    private final WalletAccessPolicy access;

    public LedgerService(LedgerPostingService posting, WalletAccessPolicy access) {
        this.posting = posting;
        this.access = access;
    }

    // Ownership is checked FIRST (before idempotency replay and before any row lock), so a caller
    // can neither move money from, nor read replayed results of, a wallet that isn't theirs.

    public TransactionResponse deposit(UUID walletId, BigDecimal amount, String key, AuthenticatedUser caller) {
        access.requireOwner(walletId, caller);
        String fingerprint = RequestFingerprint.deposit(walletId, amount);
        return idempotent(key, fingerprint, () -> posting.deposit(walletId, amount, key, fingerprint));
    }

    public TransactionResponse withdraw(UUID walletId, BigDecimal amount, String key, AuthenticatedUser caller) {
        access.requireOwner(walletId, caller);
        String fingerprint = RequestFingerprint.withdrawal(walletId, amount);
        return idempotent(key, fingerprint, () -> posting.withdraw(walletId, amount, key, fingerprint));
    }

    /** The caller must own the SOURCE wallet; the destination can be any user's wallet. */
    public TransactionResponse transfer(UUID fromWalletId, UUID toWalletId, BigDecimal amount, String key,
                                        AuthenticatedUser caller) {
        if (fromWalletId.equals(toWalletId)) {
            throw new SameWalletTransferException(fromWalletId);
        }
        access.requireOwner(fromWalletId, caller);
        String fingerprint = RequestFingerprint.transfer(fromWalletId, toWalletId, amount);
        return idempotent(key, fingerprint,
                () -> posting.transfer(fromWalletId, toWalletId, amount, key, fingerprint));
    }

    private TransactionResponse idempotent(String key, String fingerprint, Supplier<TransactionResponse> attempt) {
        try {
            return attempt.get();
        } catch (DataIntegrityViolationException ex) {
            if (!isDuplicateIdempotencyKey(ex)) {
                throw ex;
            }
            // Lost the race: another request with the same key committed first. Return its result
            // (or a 422 if that request had a different payload).
            return posting.findExisting(key, fingerprint).orElseThrow(() -> ex);
        }
    }

    static boolean isDuplicateIdempotencyKey(DataIntegrityViolationException ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (t instanceof org.hibernate.exception.ConstraintViolationException cve
                    && LedgerTransaction.IDEMPOTENCY_KEY_CONSTRAINT.equalsIgnoreCase(cve.getConstraintName())) {
                return true;
            }
        }
        String message = ex.getMostSpecificCause().getMessage();
        return message != null && message.contains(LedgerTransaction.IDEMPOTENCY_KEY_CONSTRAINT);
    }
}
