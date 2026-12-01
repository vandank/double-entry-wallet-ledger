package com.vandank.wallet.exception;

import java.util.UUID;

public class SameWalletTransferException extends RuntimeException {

    public SameWalletTransferException(UUID walletId) {
        super("Cannot transfer from a wallet to itself: " + walletId);
    }
}
