package com.vandank.wallet.service;

import java.util.UUID;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vandank.wallet.api.dto.MeResponse;
import com.vandank.wallet.config.CacheConfig;
import com.vandank.wallet.api.dto.WalletResponse;
import com.vandank.wallet.exception.EmailAlreadyUsedException;
import com.vandank.wallet.exception.WalletNotFoundException;
import com.vandank.wallet.security.AuthenticatedUser;
import com.vandank.wallet.user.Role;
import com.vandank.wallet.user.User;
import com.vandank.wallet.user.UserRepository;
import com.vandank.wallet.wallet.Wallet;
import com.vandank.wallet.wallet.WalletRepository;
import com.vandank.wallet.wallet.WalletType;

@Service
public class AccountService {

    private static final String CURRENCY = "INR";

    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final PasswordEncoder passwordEncoder;
    private final WalletAccessPolicy access;

    public AccountService(UserRepository userRepository, WalletRepository walletRepository,
                          PasswordEncoder passwordEncoder, WalletAccessPolicy access) {
        this.userRepository = userRepository;
        this.walletRepository = walletRepository;
        this.passwordEncoder = passwordEncoder;
        this.access = access;
    }

    /** Sign-up: a USER with a BCrypt-hashed password, plus their (empty) INR wallet. */
    @Transactional
    public WalletResponse createAccount(String email, String fullName, String rawPassword) {
        String normalizedEmail = email.trim().toLowerCase();
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new EmailAlreadyUsedException(normalizedEmail);
        }
        User user = userRepository.save(new User(normalizedEmail, passwordEncoder.encode(rawPassword),
                fullName.trim(), Role.USER));
        Wallet wallet = walletRepository.save(new Wallet(user, WalletType.USER, CURRENCY));
        return WalletResponse.from(wallet);
    }

    @Transactional(readOnly = true)
    public WalletResponse getWallet(UUID walletId, AuthenticatedUser caller) {
        access.requireOwnerOrAdmin(walletId, caller);
        Wallet wallet = walletRepository.findByIdAndType(walletId, WalletType.USER)
                .orElseThrow(() -> new WalletNotFoundException(walletId));
        return WalletResponse.from(wallet);
    }

    /** Cached per user. Safe: a record is immutable, and nothing in it changes after sign-up today. */
    @Cacheable(cacheNames = CacheConfig.USER_PROFILES, key = "#userId")
    @Transactional(readOnly = true)
    public MeResponse me(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("Token refers to a user that no longer exists"));
        UUID walletId = walletRepository.findByUserId(userId).map(Wallet::getId).orElse(null);
        return new MeResponse(user.getId(), user.getEmail(), user.getFullName(), user.getRole(), walletId);
    }
}
