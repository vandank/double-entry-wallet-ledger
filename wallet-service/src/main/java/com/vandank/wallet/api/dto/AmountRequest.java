package com.vandank.wallet.api.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** Body for deposits and withdrawals: a positive amount with at most 2 decimal places. */
public record AmountRequest(
        @NotNull @Positive @Digits(integer = 15, fraction = 2) BigDecimal amount) {
}
