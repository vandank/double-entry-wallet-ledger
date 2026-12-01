package com.vandank.wallet.security;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import com.vandank.wallet.user.Role;
import com.vandank.wallet.user.User;

/** Spring Security's view of one of our users, used only during login. */
public record WalletUserDetails(UUID id, String email, String passwordHash, Role role) implements UserDetails {

    public static WalletUserDetails from(User user) {
        return new WalletUserDetails(user.getId(), user.getEmail(), user.getPasswordHash(), user.getRole());
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }
}
