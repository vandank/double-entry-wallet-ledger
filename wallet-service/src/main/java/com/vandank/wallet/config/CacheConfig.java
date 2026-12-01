package com.vandank.wallet.config;

import java.time.Duration;
import java.util.List;

import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.github.benmanes.caffeine.cache.Caffeine;

/**
 * In-process caches (Caffeine), each sized and timed for the data it holds.
 *
 * <pre>
 *  service.ownerOf(id) ──► Spring cache proxy ──► Caffeine: key present? ──yes──► return cached value
 *                                                         │ no
 *                                                         ▼
 *                                           real method (SQL) ──► store result ──► return
 * </pre>
 *
 * What we deliberately do NOT cache: wallet balances and ledger entries. They change on every
 * money movement, are read under row locks to make decisions (overdraft checks), and a stale copy
 * would show or, worse, act on the wrong amount. Postgres is the single source of truth for money.
 */
@Configuration
@EnableCaching
public class CacheConfig {

    /** walletId -> ownerUserId. A wallet's owner can never change, so entries can't go stale. */
    public static final String WALLET_OWNERS = "walletOwners";

    /** userId -> MeResponse (profile + wallet id). Read on every page load, rarely changes. */
    public static final String USER_PROFILES = "userProfiles";

    @Bean
    CacheManager cacheManager() {
        CaffeineCacheManager manager = new CaffeineCacheManager();
        manager.registerCustomCache(WALLET_OWNERS, Caffeine.newBuilder()
                .maximumSize(100_000)                       // ~ a few MB; LRU-like eviction beyond that
                .expireAfterAccess(Duration.ofHours(1))     // immutable data: only drop cold entries
                .recordStats()                              // hit/miss counters -> /actuator/metrics
                .build());
        manager.registerCustomCache(USER_PROFILES, Caffeine.newBuilder()
                .maximumSize(10_000)
                .expireAfterWrite(Duration.ofMinutes(5))    // bounds staleness if profiles become editable
                .recordStats()
                .build());
        // Fixed set of caches: a typo in a cache name fails fast instead of creating a new cache.
        manager.setCacheNames(List.of());
        return manager;
    }
}
