package com.example.demo.wallet;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface WalletRepository extends JpaRepository<Wallet, UUID> {

    Optional<Wallet> findByUserId(UUID userId);

    Optional<Wallet> findByType(WalletType type);

    // Public endpoints only ever see USER wallets; the SYSTEM wallet is internal plumbing.
    Optional<Wallet> findByIdAndType(UUID id, WalletType type);
}