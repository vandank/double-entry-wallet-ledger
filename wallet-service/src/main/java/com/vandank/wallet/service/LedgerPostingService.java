package com.vandank.wallet.service;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vandank.wallet.api.dto.TransactionResponse;
import com.vandank.wallet.exception.IdempotencyKeyReusedException;
import com.vandank.wallet.exception.WalletNotFoundException;
import com.vandank.wallet.ledger.EntryDirection;
import com.vandank.wallet.ledger.LedgerEntry;
import com.vandank.wallet.ledger.LedgerEntryRepository;
import com.vandank.wallet.ledger.LedgerTransaction;
import com.vandank.wallet.ledger.LedgerTransactionRepository;
import com.vandank.wallet.ledger.TransactionType;
import com.vandank.wallet.wallet.Wallet;
import com.vandank.wallet.wallet.WalletRepository;
import com.vandank.wallet.wallet.WalletType;

/**
 * Writes money movements to the ledger. Each public method is ONE database transaction:
 * either the transaction row, both entries and both balance updates are committed, or nothing is.
 *
 * <h2>Locking rules (deadlock prevention)</h2>
 * Every method row-locks the wallets it touches (SELECT ... FOR UPDATE) before reading balances,
 * and always in the same global order:
 * <ol>
 *   <li>USER wallets, sorted by their UUID string;</li>
 *   <li>then the SYSTEM wallet, always last.</li>
 * </ol>
 * A deadlock needs two requests that each hold a lock the other wants. With one global order,
 * nobody ever waits for a lock "earlier" in the order than one it already holds, so no cycle can
 * form. Locking SYSTEM last also keeps its lock (the hottest row) held for the shortest time.
 *
 * Callers should use {@link LedgerService}, which also handles the duplicate-key race.
 */
@Service
public class LedgerPostingService {

    /** Same order everywhere. UUID strings are lowercase hex, so this matches Postgres' uuid order. */
    private static final Comparator<UUID> LOCK_ORDER = Comparator.comparing(UUID::toString);

    private final WalletRepository walletRepository;
    private final LedgerTransactionRepository transactionRepository;
    private final LedgerEntryRepository entryRepository;

    public LedgerPostingService(WalletRepository walletRepository,
                                LedgerTransactionRepository transactionRepository,
                                LedgerEntryRepository entryRepository) {
        this.walletRepository = walletRepository;
        this.transactionRepository = transactionRepository;
        this.entryRepository = entryRepository;
    }

    /** Money arrives from outside: SYSTEM DEBIT, user CREDIT. */
    @Transactional
    public TransactionResponse deposit(UUID walletId, BigDecimal amount, String key, String fingerprint) {
        Optional<TransactionResponse> replay = replayIfSeen(key, fingerprint);
        if (replay.isPresent()) {
            return replay.get();
        }

        Wallet user = lockUserWallets(walletId).get(walletId);
        Wallet system = lockSystemWallet();

        system.debit(amount);
        user.credit(amount);

        LedgerTransaction tx = record(TransactionType.DEPOSIT, key, fingerprint, "Deposit", user);
        entryRepository.save(new LedgerEntry(tx, system, EntryDirection.DEBIT, amount, system.getBalance()));
        entryRepository.save(new LedgerEntry(tx, user, EntryDirection.CREDIT, amount, user.getBalance()));

        return new TransactionResponse(tx.getId(), tx.getType(), user.getId(), null,
                amount, user.getBalance(), tx.getCreatedAt());
    }

    /** Money leaves to the outside: user DEBIT, SYSTEM CREDIT. */
    @Transactional
    public TransactionResponse withdraw(UUID walletId, BigDecimal amount, String key, String fingerprint) {
        Optional<TransactionResponse> replay = replayIfSeen(key, fingerprint);
        if (replay.isPresent()) {
            return replay.get();
        }

        Wallet user = lockUserWallets(walletId).get(walletId);
        Wallet system = lockSystemWallet();

        user.debit(amount);          // throws InsufficientFundsException -> whole transaction rolls back
        system.credit(amount);

        LedgerTransaction tx = record(TransactionType.WITHDRAWAL, key, fingerprint, "Withdrawal", user);
        entryRepository.save(new LedgerEntry(tx, user, EntryDirection.DEBIT, amount, user.getBalance()));
        entryRepository.save(new LedgerEntry(tx, system, EntryDirection.CREDIT, amount, system.getBalance()));

        return new TransactionResponse(tx.getId(), tx.getType(), user.getId(), null,
                amount, user.getBalance(), tx.getCreatedAt());
    }

    /** Money moves between two users: sender DEBIT, receiver CREDIT. The SYSTEM wallet is not involved. */
    @Transactional
    public TransactionResponse transfer(UUID fromWalletId, UUID toWalletId, BigDecimal amount,
                                        String key, String fingerprint) {
        Optional<TransactionResponse> replay = replayIfSeen(key, fingerprint);
        if (replay.isPresent()) {
            return replay.get();
        }

        Map<UUID, Wallet> locked = lockUserWallets(fromWalletId, toWalletId);
        Wallet from = locked.get(fromWalletId);
        Wallet to = locked.get(toWalletId);

        from.debit(amount);
        to.credit(amount);

        LedgerTransaction tx = record(TransactionType.TRANSFER, key, fingerprint, "Transfer", from);
        entryRepository.save(new LedgerEntry(tx, from, EntryDirection.DEBIT, amount, from.getBalance()));
        entryRepository.save(new LedgerEntry(tx, to, EntryDirection.CREDIT, amount, to.getBalance()));

        return new TransactionResponse(tx.getId(), tx.getType(), from.getId(), to.getId(),
                amount, from.getBalance(), tx.getCreatedAt());
    }

    /** Looks up an already-committed transaction by key, in a fresh read-only transaction. */
    @Transactional(readOnly = true)
    public Optional<TransactionResponse> findExisting(String key, String fingerprint) {
        return replayIfSeen(key, fingerprint);
    }

    // ------------------------------------------------------------------------------ helpers

    /**
     * Idempotency: if this key was already used, return the ORIGINAL result (no money moves).
     * If it was used for a different payload, refuse.
     */
    private Optional<TransactionResponse> replayIfSeen(String key, String fingerprint) {
        return transactionRepository.findByIdempotencyKey(key).map(tx -> {
            if (tx.getRequestHash() != null && !tx.getRequestHash().equals(fingerprint)) {
                throw new IdempotencyKeyReusedException(key);
            }
            return toResponse(tx);
        });
    }

    /** Rebuilds the response of an earlier transaction from its two ledger entries. */
    private TransactionResponse toResponse(LedgerTransaction tx) {
        List<LedgerEntry> entries = entryRepository.findByTransactionId(tx.getId());
        LedgerEntry debit = leg(entries, EntryDirection.DEBIT);
        LedgerEntry credit = leg(entries, EntryDirection.CREDIT);

        // The "primary" leg is the one belonging to the wallet that asked for the transaction.
        LedgerEntry primary = tx.getType() == TransactionType.DEPOSIT ? credit : debit;
        UUID counterparty = tx.getType() == TransactionType.TRANSFER ? credit.getWallet().getId() : null;

        return new TransactionResponse(tx.getId(), tx.getType(), primary.getWallet().getId(), counterparty,
                primary.getAmount(), primary.getBalanceAfter(), tx.getCreatedAt());
    }

    private static LedgerEntry leg(List<LedgerEntry> entries, EntryDirection direction) {
        return entries.stream().filter(e -> e.getDirection() == direction).findFirst()
                .orElseThrow(() -> new IllegalStateException("Transaction is missing its " + direction + " entry"));
    }

    /**
     * Locks the given USER wallets in the global lock order and returns them by id.
     * A missing (or SYSTEM) wallet id is reported as not found.
     */
    private Map<UUID, Wallet> lockUserWallets(UUID... walletIds) {
        Map<UUID, Wallet> locked = new LinkedHashMap<>();
        Stream.of(walletIds).distinct().sorted(LOCK_ORDER).forEach(id -> locked.put(id,
                walletRepository.findByIdAndTypeForUpdate(id, WalletType.USER)
                        .orElseThrow(() -> new WalletNotFoundException(id))));
        return locked;
    }

    private Wallet lockSystemWallet() {
        return walletRepository.findByIdAndTypeForUpdate(SystemWallet.ID, WalletType.SYSTEM)
                .orElseThrow(() -> new IllegalStateException("System wallet is missing"));
    }

    /**
     * Inserts the transaction row and flushes immediately, so a duplicate Idempotency-Key
     * (a concurrent request with the same key that committed first) fails HERE with a
     * unique-constraint violation, which LedgerService turns into a replay.
     */
    private LedgerTransaction record(TransactionType type, String key, String fingerprint,
                                     String description, Wallet initiatingWallet) {
        return transactionRepository.saveAndFlush(
                new LedgerTransaction(type, key, fingerprint, description, initiatingWallet.getUser()));
    }
}
