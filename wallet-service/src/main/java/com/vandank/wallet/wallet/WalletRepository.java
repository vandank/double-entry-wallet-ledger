package com.vandank.wallet.wallet;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface WalletRepository extends JpaRepository<Wallet, UUID> {

    Optional<Wallet> findByUserId(UUID userId);

    Optional<Wallet> findByType(WalletType type);

    // Public endpoints only ever see USER wallets; the SYSTEM wallet is internal plumbing.
    Optional<Wallet> findByIdAndType(UUID id, WalletType type);

    boolean existsByIdAndType(UUID id, WalletType type);

    /** Just the owner's id: no need to load the whole wallet (or its balance) for an access check. */
    @Query("select w.user.id from Wallet w where w.id = :id and w.type = :type")
    Optional<UUID> findOwnerId(@Param("id") UUID id, @Param("type") WalletType type);

    /**
     * Loads a wallet AND row-locks it until the surrounding DB transaction ends
     * (PostgreSQL: SELECT ... FOR NO KEY UPDATE). Any other transaction that tries to lock the
     * same row waits. Only call this from inside a @Transactional method, and always lock
     * wallets in the global order defined in LedgerPostingService, or two requests can deadlock.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from Wallet w where w.id = :id and w.type = :type")
    Optional<Wallet> findByIdAndTypeForUpdate(@Param("id") UUID id, @Param("type") WalletType type);

    @Query("select coalesce(sum(w.balance), 0) from Wallet w")
    BigDecimal sumOfAllBalances();
}
