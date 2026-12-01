package com.vandank.wallet.security;

import java.util.List;
import java.util.UUID;

import org.springframework.security.oauth2.jwt.Jwt;

import com.vandank.wallet.user.Role;

/**
 * The caller of the current request, taken from a validated JWT. Controllers pass it to services
 * explicitly, which keeps services free of static SecurityContext lookups and easy to unit-test.
 */
public record AuthenticatedUser(UUID id, boolean admin) {

    public static AuthenticatedUser from(Jwt jwt) {
        List<String> roles = jwt.getClaimAsStringList(TokenService.ROLES_CLAIM);
        boolean admin = roles != null && roles.contains(Role.ADMIN.name());
        return new AuthenticatedUser(UUID.fromString(jwt.getSubject()), admin);
    }
}
