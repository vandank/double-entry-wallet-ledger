package com.vandank.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class RequestFingerprintTest {

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();

    @Test
    void sameRequestGivesSameFingerprintRegardlessOfScale() {
        assertThat(RequestFingerprint.deposit(a, new BigDecimal("100")))
                .isEqualTo(RequestFingerprint.deposit(a, new BigDecimal("100.00")))
                .hasSize(64);
    }

    @Test
    void anyDifferenceInThePayloadChangesTheFingerprint() {
        String base = RequestFingerprint.transfer(a, b, new BigDecimal("5"));
        assertThat(RequestFingerprint.transfer(b, a, new BigDecimal("5"))).isNotEqualTo(base);
        assertThat(RequestFingerprint.transfer(a, b, new BigDecimal("5.01"))).isNotEqualTo(base);
        assertThat(RequestFingerprint.deposit(a, new BigDecimal("5")))
                .isNotEqualTo(RequestFingerprint.withdrawal(a, new BigDecimal("5")));
    }
}
