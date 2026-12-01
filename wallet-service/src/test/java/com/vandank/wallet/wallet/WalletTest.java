package com.vandank.wallet.wallet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.vandank.wallet.exception.InsufficientFundsException;
import com.vandank.wallet.user.Role;
import com.vandank.wallet.user.User;

/** Pure unit tests of the Wallet money rules: no Spring, no database. */
class WalletTest {

    private static Wallet userWallet() {
        return new Wallet(new User("u@example.com", "hash", "U", Role.USER), WalletType.USER, "INR");
    }

    @Test
    void newWalletStartsAtZero() {
        assertThat(userWallet().getBalance()).isEqualByComparingTo("0");
    }

    @Test
    void creditAndDebitChangeTheBalance() {
        Wallet w = userWallet();
        w.credit(new BigDecimal("100.50"));
        w.debit(new BigDecimal("40.25"));
        assertThat(w.getBalance()).isEqualByComparingTo("60.25");
    }

    @Test
    void userWalletCanBeDebitedToExactlyZero() {
        Wallet w = userWallet();
        w.credit(new BigDecimal("10"));
        w.debit(new BigDecimal("10"));
        assertThat(w.getBalance()).isEqualByComparingTo("0");
    }

    @Test
    void userWalletCannotGoNegative() {
        Wallet w = userWallet();
        w.credit(new BigDecimal("10"));
        assertThatThrownBy(() -> w.debit(new BigDecimal("10.01")))
                .isInstanceOf(InsufficientFundsException.class);
        assertThat(w.getBalance()).as("a failed debit leaves the balance untouched")
                .isEqualByComparingTo("10");
    }

    @Test
    void systemWalletMayGoNegative() {
        Wallet system = new Wallet(null, WalletType.SYSTEM, "INR");
        system.debit(new BigDecimal("500"));
        assertThat(system.getBalance()).isEqualByComparingTo("-500");
    }

    @Test
    void zeroNegativeAndNullAmountsAreRejected() {
        Wallet w = userWallet();
        assertThatThrownBy(() -> w.credit(BigDecimal.ZERO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> w.credit(new BigDecimal("-1"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> w.debit(null)).isInstanceOf(IllegalArgumentException.class);
    }
}
