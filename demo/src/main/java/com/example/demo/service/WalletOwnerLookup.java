package com.example.demo.service;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.demo.wallet.WalletRepository;
import com.example.demo.wallet.WalletType;

/** Answers "which user owns this USER wallet?" (empty if no such USER wallet). */
@Service
public class WalletOwnerLookup {

    private final WalletRepository walletRepository;

    public WalletOwnerLookup(WalletRepository walletRepository) {
        this.walletRepository = walletRepository;
    }

    @Transactional(readOnly = true)
    public Optional<UUID> ownerOf(UUID walletId) {
        return walletRepository.findOwnerId(walletId, WalletType.USER);
    }
}
