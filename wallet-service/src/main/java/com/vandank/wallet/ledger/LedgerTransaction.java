package com.vandank.wallet.ledger;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.hibernate.annotations.Immutable;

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

/**
 * One business event (deposit, withdrawal, transfer). Its money movements are the LedgerEntry
 * rows that point at it. Append-only: @Immutable here, plus a DB trigger (V3).
 */
@Entity
@Immutable
@Table(name = "transactions")
public class LedgerTransaction {

    /** Name of the unique constraint on idempotency_key (see V4). */
    public static final String IDEMPOTENCY_KEY_CONSTRAINT = "uq_transactions_idempotency_key";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransactionType type;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 100)
    private String idempotencyKey;

    /** SHA-256 of the original request payload; null for rows written before V4. */
    @Column(name = "request_hash", length = 64)
    private String requestHash;

    @Column(length = 255)
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "initiated_by")
    private User initiatedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected LedgerTransaction() {
        // Required by JPA
    }

    public LedgerTransaction(TransactionType type, String idempotencyKey, String requestHash,
                             String description, User initiatedBy) {
        this.type = type;
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        this.description = description;
        this.initiatedBy = initiatedBy;
    }

    @PrePersist
    void onCreate() {
        // Postgres TIMESTAMPTZ stores microseconds; truncate so the value we return equals what is stored.
        this.createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public UUID getId() { return id; }
    public TransactionType getType() { return type; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getRequestHash() { return requestHash; }
    public String getDescription() { return description; }
    public User getInitiatedBy() { return initiatedBy; }
    public Instant getCreatedAt() { return createdAt; }
}
