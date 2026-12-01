package com.example.demo.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.demo.api.dto.WalletResponse;
import com.example.demo.exception.EmailAlreadyUsedException;
import com.example.demo.exception.WalletNotFoundException;
import com.example.demo.user.Role;
import com.example.demo.user.User;
import com.example.demo.user.UserRepository;
import com.example.demo.wallet.Wallet;
import com.example.demo.wallet.WalletRepository;
import com.example.demo.wallet.WalletType;


@Service
public class AccountService {
    //Temporary: replaced by a real BCrypt hash when we add JWT authentication.
    private static final String PLACEHOLDER_HASH = "NOT_SET_UNTIL_AUTH_PHASE";
    private static final String CURRENCY = "INR";

    private final UserRepository userRepository;
    private final WalletRepository walletRepository;

    public AccountService(UserRepository userRepository, WalletRepository walletRepository){
        this.userRepository = userRepository;
        this.walletRepository = walletRepository;
    }

    @Transactional
    public WalletResponse createAccount(String email, String fullName){
        if(userRepository.existsByEmail(email)){
            throw new EmailAlreadyUsedException(email);
        }
        User user = userRepository.save(new User(email, PLACEHOLDER_HASH, fullName, Role.USER));
        Wallet wallet = walletRepository.save(new Wallet(user, WalletType.USER, CURRENCY));
        return WalletResponse.from(wallet);
    }

    @Transactional(readOnly = true)
    public WalletResponse getWallet(UUID walletId){
        Wallet wallet = walletRepository.findByIdAndType(walletId, WalletType.USER)
                .orElseThrow(() -> new WalletNotFoundException(walletId));
        return WalletResponse.from(wallet);
    }
}
