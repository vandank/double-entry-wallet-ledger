package com.vandank.wallet.wallet;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import com.vandank.wallet.exception.InsufficientFundsException;
import com.vandank.wallet.user.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "wallets")
public class Wallet {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private WalletType type;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal balance;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Wallet() {
        // required by JPA
    }

    public Wallet(User user, WalletType type, String currency) {
        this.user = user;
        this.type = type;
        this.currency = currency;
        this.balance = BigDecimal.ZERO;
    }

    @PrePersist
    void onCreate() {
        // Postgres TIMESTAMPTZ stores microseconds; truncate so the value we return equals what is stored.
        this.createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public void credit(BigDecimal amount){
        requirePositive(amount);
        // BigDecimal is immutable: add() returns a NEW object, so we must assign it back.
        this.balance = this.balance.add(amount);
    }

    public void debit(BigDecimal amount){
        requirePositive(amount);
        BigDecimal newBalance = this.balance.subtract(amount);
        // Only USER wallets must stay >= 0. The SYSTEM wallet ("outside world") may go negative.
        if(this.type == WalletType.USER && newBalance.signum() < 0){
            throw new InsufficientFundsException(this.id, this.balance, amount);
        }
        this.balance = newBalance;
    }

    private static void requirePositive(BigDecimal amount){
        if(amount == null || amount.signum() <= 0){
            throw new IllegalArgumentException("Amount must be positive");
        }
    }

    public UUID getId() { return id; }
    public User getUser() { return user; }
    public WalletType getType() { return type; }
    public String getCurrency() { return currency; }
    public BigDecimal getBalance() { return balance; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
}