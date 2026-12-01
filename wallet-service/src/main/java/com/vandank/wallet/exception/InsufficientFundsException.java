package com.vandank.wallet.exception;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

public class InsufficientFundsException extends RuntimeException {

    public InsufficientFundsException(UUID walletId, BigDecimal balance, BigDecimal requested) {
        super("Insufficient funds in wallet " + walletId
                + ": balance " + balance.setScale(2, RoundingMode.HALF_EVEN)
                + ", requested " + requested.setScale(2, RoundingMode.HALF_EVEN));
    }
}
