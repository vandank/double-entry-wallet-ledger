package com.vandank.wallet.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.vandank.wallet.wallet.Wallet;
import com.vandank.wallet.wallet.WalletType;

/** Admin view of a wallet: includes the SYSTEM wallet, type and optimistic-lock version. */
public record AdminWalletResponse(UUID walletId, UUID userId, WalletType type, String currency,
                                  BigDecimal balance, long version, Instant createdAt) {

    public AdminWalletResponse {
        balance = Money.forApi(balance);
    }

    public static AdminWalletResponse from(Wallet w) {
        UUID userId = w.getUser() == null ? null : w.getUser().getId();
        return new AdminWalletResponse(w.getId(), userId, w.getType(), w.getCurrency(),
                w.getBalance(), w.getVersion(), w.getCreatedAt());
    }
}
