package com.vandank.wallet.service;

import java.util.Optional;
import java.util.UUID;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vandank.wallet.config.CacheConfig;
import com.vandank.wallet.wallet.WalletRepository;
import com.vandank.wallet.wallet.WalletType;

/** Answers "which user owns this USER wallet?" (empty if no such USER wallet). */
@Service
public class WalletOwnerLookup {

    private final WalletRepository walletRepository;

    public WalletOwnerLookup(WalletRepository walletRepository) {
        this.walletRepository = walletRepository;
    }

    /**
     * Cached: called on every wallet request (the access check). "unless" skips caching misses,
     * so random/unknown ids sent by a client can't fill the cache with junk entries.
     * For Optional results, #result is the value inside the Optional (or null when empty).
     */
    @Cacheable(cacheNames = CacheConfig.WALLET_OWNERS, key = "#walletId", unless = "#result == null")
    @Transactional(readOnly = true)
    public Optional<UUID> ownerOf(UUID walletId) {
        return walletRepository.findOwnerId(walletId, WalletType.USER);
    }
}
