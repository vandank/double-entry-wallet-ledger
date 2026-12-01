package com.vandank.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import com.vandank.wallet.api.dto.TransactionResponse;
import com.vandank.wallet.exception.SameWalletTransferException;
import com.vandank.wallet.exception.WalletNotFoundException;
import com.vandank.wallet.ledger.LedgerTransaction;
import com.vandank.wallet.ledger.TransactionType;
import com.vandank.wallet.security.AuthenticatedUser;

/** Unit tests of the orchestration logic, with the transactional posting layer mocked out. */
@ExtendWith(MockitoExtension.class)
class LedgerServiceTest {

    @Mock
    LedgerPostingService posting;

    @Mock
    WalletAccessPolicy access;

    @InjectMocks
    LedgerService service;

    private final AuthenticatedUser caller = new AuthenticatedUser(UUID.randomUUID(), false);
    private final UUID wallet = UUID.randomUUID();
    private final BigDecimal amount = new BigDecimal("10.00");

    private TransactionResponse sampleResponse() {
        return new TransactionResponse(UUID.randomUUID(), TransactionType.DEPOSIT, wallet, null,
                amount, amount, Instant.now());
    }

    /** What Spring throws when Postgres rejects an INSERT because of a unique constraint. */
    private static DataIntegrityViolationException uniqueViolation(String constraint) {
        return new DataIntegrityViolationException("could not execute statement",
                new org.hibernate.exception.ConstraintViolationException(
                        "duplicate key", new SQLException("duplicate key", "23505"), constraint));
    }

    @Test
    void depositChecksOwnershipBeforeTouchingTheLedger() {
        doThrow(new WalletNotFoundException(wallet)).when(access).requireOwner(wallet, caller);

        assertThatThrownBy(() -> service.deposit(wallet, amount, "k1", caller))
                .isInstanceOf(WalletNotFoundException.class);
        verifyNoInteractions(posting);
    }

    @Test
    void lostIdempotencyRaceReturnsTheWinnersResult() {
        TransactionResponse winner = sampleResponse();
        when(posting.deposit(eq(wallet), eq(amount), eq("k1"), anyString()))
                .thenThrow(uniqueViolation(LedgerTransaction.IDEMPOTENCY_KEY_CONSTRAINT));
        when(posting.findExisting(eq("k1"), anyString())).thenReturn(Optional.of(winner));

        assertThat(service.deposit(wallet, amount, "k1", caller)).isSameAs(winner);
    }

    @Test
    void otherConstraintViolationsAreNotSwallowed() {
        when(posting.deposit(any(), any(), anyString(), anyString()))
                .thenThrow(uniqueViolation("some_other_constraint"));

        assertThatThrownBy(() -> service.deposit(wallet, amount, "k1", caller))
                .isInstanceOf(DataIntegrityViolationException.class);
        verify(posting, never()).findExisting(anyString(), anyString());
    }

    @Test
    void transferToTheSameWalletIsRejectedUpFront() {
        assertThatThrownBy(() -> service.transfer(wallet, wallet, amount, "k1", caller))
                .isInstanceOf(SameWalletTransferException.class);
        verifyNoInteractions(posting, access);
    }

    @Test
    void transferOnlyRequiresOwnershipOfTheSourceWallet() {
        UUID other = UUID.randomUUID();
        when(posting.transfer(eq(wallet), eq(other), eq(amount), eq("k2"), anyString()))
                .thenReturn(sampleResponse());

        service.transfer(wallet, other, amount, "k2", caller);

        verify(access).requireOwner(wallet, caller);
        verify(access, never()).requireOwner(other, caller);
    }
}
