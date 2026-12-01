package com.example.demo.service;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.demo.api.dto.TransactionResponse;
import com.example.demo.exception.WalletNotFoundException;
import com.example.demo.ledger.EntryDirection;
import com.example.demo.ledger.LedgerEntry;
import com.example.demo.ledger.LedgerEntryRepository;
import com.example.demo.ledger.LedgerTransaction;
import com.example.demo.ledger.LedgerTransactionRepository;
import com.example.demo.ledger.TransactionType;
import com.example.demo.wallet.Wallet;
import com.example.demo.wallet.WalletRepository;
import com.example.demo.wallet.WalletType;

@Service
public class LedgerService {

    private final WalletRepository walletRepository;
    private final LedgerTransactionRepository transactionRepository;
    private final LedgerEntryRepository entryRepository;

    public LedgerService(WalletRepository walletRepository,
                         LedgerTransactionRepository transactionRepository,
                         LedgerEntryRepository entryRepository) {
        this.walletRepository = walletRepository;
        this.transactionRepository = transactionRepository;
        this.entryRepository = entryRepository;
    }

    @Transactional
    public TransactionResponse deposit(UUID walletId, BigDecimal amount, String idempotencyKey) {
        // 1. Same key seen before? Return the original result instead of depositing again.
        Optional<LedgerTransaction> existing = transactionRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            LedgerEntry credit = entryRepository
                    .findByTransactionIdAndDirection(existing.get().getId(), EntryDirection.CREDIT)
                    .orElseThrow(() -> new IllegalStateException("Transaction has no credit entry"));
            return new TransactionResponse(
                    existing.get().getId(), credit.getWallet().getId(),
                    credit.getAmount(), credit.getBalanceAfter());
        }

        // 2. Load both sides: the user's wallet and the "outside world" wallet.
        //    Only USER wallets can receive deposits; the SYSTEM wallet id looks like "not found".
        Wallet target = walletRepository.findByIdAndType(walletId, WalletType.USER)
                .orElseThrow(() -> new WalletNotFoundException(walletId));
        Wallet system = walletRepository.findByType(WalletType.SYSTEM)
                .orElseThrow(() -> new IllegalStateException("System wallet is missing"));

        // 3. Record the business event.
        LedgerTransaction tx = transactionRepository.save(new LedgerTransaction(
                TransactionType.DEPOSIT, idempotencyKey, "Deposit", target.getUser()));

        // 4. Move the money: money leaves the system wallet and arrives in the user's wallet.
        system.debit(amount);
        target.credit(amount);

        // 5. Write the two ledger entries (the permanent record).
        entryRepository.save(new LedgerEntry(
                tx, system, EntryDirection.DEBIT, amount, system.getBalance()));
        entryRepository.save(new LedgerEntry(
                tx, target, EntryDirection.CREDIT, amount, target.getBalance()));

        return new TransactionResponse(tx.getId(), target.getId(), amount, target.getBalance());
    }
}