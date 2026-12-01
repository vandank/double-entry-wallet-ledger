package com.example.demo.exception;

import java.math.BigDecimal;
import java.util.UUID;

public class InsufficientFundsException extends RuntimeException {

    public InsufficientFundsException(UUID walletId, BigDecimal balance, BigDecimal requested) {
        super("Insufficient funds in wallet " + walletId
                + ": balance " + balance + ", requested " + requested);
    }
}