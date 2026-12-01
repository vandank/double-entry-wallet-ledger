package com.example.demo.ledger;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.Immutable;

import com.example.demo.user.User;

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

@Entity 
@Immutable 
@Table(name = "transactions")
public class LedgerTransaction {

    @Id 
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransactionType type;


    @Column(name = "idempotency_key", nullable = false, unique = true, length = 100)
    private String idempotencyKey;

    @Column(length = 255)
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "initiated_by")
    private User initiatedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected LedgerTransaction(){
        //Required by JPA
    }

    public LedgerTransaction(TransactionType type, String idempotencyKey, String description, User initiatedBy){
        this.type = type;
        this.idempotencyKey = idempotencyKey;
        this.description = description;
        this.initiatedBy = initiatedBy;
    }

    @PrePersist
    void onCreate(){
        this.createdAt = Instant.now();
    }

    public UUID getId() {return id;}
    public TransactionType getType() {return type;}
    public String getIdempotencyKey() {return idempotencyKey;}
    public String getDescription() {return description;}
    public User getInitiatedBy(){ return initiatedBy;}
    public Instant getCreatedAt() {return createdAt;}

}
