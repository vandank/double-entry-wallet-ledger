package com.vandank.wallet.api.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Formats money for API responses.
 *
 * The DB stores NUMERIC(19,4), but the API only accepts 2 decimal places, so every stored
 * amount fits exactly in 2 decimals. Normalising the scale means clients always see "100.50"
 * and never "100.5000" or "0".
 */
final class Money {

    private Money() {
    }

    static BigDecimal forApi(BigDecimal amount) {
        // HALF_EVEN ("banker's rounding") is the standard money rounding mode. With the 2-decimal
        // input rule it never actually rounds anything.
        return amount == null ? null : amount.setScale(2, RoundingMode.HALF_EVEN);
    }
}
