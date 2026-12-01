package com.vandank.wallet.api.dto;

import java.math.BigDecimal;
import java.util.UUID;

import com.vandank.wallet.wallet.Wallet;

public record WalletResponse(UUID walletId, UUID userId, String currency, BigDecimal balance) {

    public WalletResponse {
        balance = Money.forApi(balance);
    }

    public static WalletResponse from(Wallet wallet) {
        UUID userId = wallet.getUser() == null ? null : wallet.getUser().getId();
        return new WalletResponse(wallet.getId(), userId, wallet.getCurrency(), wallet.getBalance());
    }
}