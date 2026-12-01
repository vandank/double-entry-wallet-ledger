package com.vandank.wallet.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.vandank.wallet.api.dto.TransactionResponse;
import com.vandank.wallet.api.dto.WalletResponse;
import com.vandank.wallet.security.AuthenticatedUser;
import com.vandank.wallet.service.AccountService;
import com.vandank.wallet.service.LedgerQueryService;
import com.vandank.wallet.service.LedgerService;
import com.vandank.wallet.user.UserRepository;

/**
 * Hammers the ledger from many threads at once and checks that money is neither created nor lost.
 *
 * All threads wait on a "starting gun" latch, then fire together, which maximises contention:
 * opposite-direction transfers (the classic deadlock scenario), deposits and withdrawals that all
 * fight over the hot SYSTEM wallet row, and many copies of one idempotent request.
 */
class ConcurrencyIntegrationTest extends IntegrationTest {

    @Autowired
    AccountService accountService;
    @Autowired
    LedgerService ledgerService;
    @Autowired
    LedgerQueryService queryService;
    @Autowired
    UserRepository userRepository;
    @Autowired
    JdbcTemplate jdbc;

    private record Party(AuthenticatedUser user, UUID walletId) {
    }

    private Party newParty(String name) {
        String email = name + "-" + UUID.randomUUID() + "@example.com";
        WalletResponse wallet = accountService.createAccount(email, name, "password-123");
        return new Party(new AuthenticatedUser(wallet.userId(), false), wallet.walletId());
    }

    private BigDecimal balance(Party p) {
        return accountService.getWallet(p.walletId(), p.user()).balance();
    }

    /** Runs all tasks at the same moment and returns their results (rethrowing any failure). */
    private static <T> List<T> runTogether(List<Callable<T>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(16);
        try {
            CountDownLatch startingGun = new CountDownLatch(1);
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    startingGun.await();
                    return task.call();
                }));
            }
            startingGun.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> f : futures) {
                results.add(f.get());   // throws ExecutionException if any task failed
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void parallelOppositeTransfersDepositsAndWithdrawalsKeepTheBooksBalanced() throws Exception {
        Party a = newParty("a");
        Party b = newParty("b");
        ledgerService.deposit(a.walletId(), new BigDecimal("1000"), "seed-" + UUID.randomUUID(), a.user());
        ledgerService.deposit(b.walletId(), new BigDecimal("1000"), "seed-" + UUID.randomUUID(), b.user());

        List<Callable<TransactionResponse>> tasks = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            // A -> B and B -> A at the same time: deadlocks here if locks weren't taken in a fixed order.
            tasks.add(() -> ledgerService.transfer(a.walletId(), b.walletId(), new BigDecimal("3.00"),
                    "ab-" + UUID.randomUUID(), a.user()));
            tasks.add(() -> ledgerService.transfer(b.walletId(), a.walletId(), new BigDecimal("2.00"),
                    "ba-" + UUID.randomUUID(), b.user()));
            tasks.add(() -> ledgerService.deposit(a.walletId(), new BigDecimal("1.50"),
                    "da-" + UUID.randomUUID(), a.user()));
            tasks.add(() -> ledgerService.withdraw(b.walletId(), new BigDecimal("0.50"),
                    "wb-" + UUID.randomUUID(), b.user()));
        }

        List<TransactionResponse> results = runTogether(tasks);

        assertThat(results).hasSize(200).allSatisfy(r -> assertThat(r.transactionId()).isNotNull());
        // A: 1000 - 50*3 + 50*2 + 50*1.5 = 1025.00 ; B: 1000 + 50*3 - 50*2 - 50*0.5 = 1025.00
        assertThat(balance(a)).isEqualByComparingTo("1025.00");
        assertThat(balance(b)).isEqualByComparingTo("1025.00");
        assertThat(queryService.reconcile().healthy()).isTrue();
    }

    @Test
    void manyCopiesOfTheSameRequestMoveMoneyExactlyOnce() throws Exception {
        Party c = newParty("c");
        String key = "same-" + UUID.randomUUID();

        List<Callable<TransactionResponse>> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            tasks.add(() -> ledgerService.deposit(c.walletId(), new BigDecimal("42.00"), key, c.user()));
        }
        List<TransactionResponse> results = runTogether(tasks);

        assertThat(results).extracting(TransactionResponse::transactionId).containsOnly(results.get(0).transactionId());
        assertThat(balance(c)).isEqualByComparingTo("42.00");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM transactions WHERE idempotency_key = ?",
                Integer.class, key)).isEqualTo(1);
    }

    @Test
    void parallelWithdrawalsNeverOverdraw() throws Exception {
        Party d = newParty("d");
        ledgerService.deposit(d.walletId(), new BigDecimal("100"), "seed-" + UUID.randomUUID(), d.user());

        // 30 withdrawals of 10 against a balance of 100: exactly 10 may succeed.
        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            tasks.add(() -> {
                try {
                    ledgerService.withdraw(d.walletId(), BigDecimal.TEN, "w-" + UUID.randomUUID(), d.user());
                    return true;
                } catch (com.vandank.wallet.exception.InsufficientFundsException e) {
                    return false;
                }
            });
        }
        List<Boolean> outcomes = runTogether(tasks);

        assertThat(outcomes).filteredOn(ok -> ok).hasSize(10);
        assertThat(balance(d)).isEqualByComparingTo("0");
    }
}
