package com.vandank.wallet.security;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vandank.wallet.user.UserRepository;

/** Loads a user by email for the login check. */
@Service
public class DatabaseUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public DatabaseUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String email) {
        return userRepository.findByEmail(email.trim().toLowerCase())
                .map(WalletUserDetails::from)
                // Login turns this into the same "bad credentials" error as a wrong password,
                // so attackers can't use the login form to find out which emails are registered.
                .orElseThrow(() -> new UsernameNotFoundException("No user with that email"));
    }
}
