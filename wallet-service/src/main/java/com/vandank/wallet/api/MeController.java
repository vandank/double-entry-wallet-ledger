package com.vandank.wallet.api;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.vandank.wallet.api.dto.MeResponse;
import com.vandank.wallet.security.AuthenticatedUser;
import com.vandank.wallet.service.AccountService;

import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Profile", description = "The logged-in user")
@RestController
public class MeController {

    private final AccountService accountService;

    public MeController(AccountService accountService) {
        this.accountService = accountService;
    }

    /** Who am I, and what is my wallet id? (Clients call this right after login.) */
    @GetMapping("/api/me")
    public MeResponse me(@AuthenticationPrincipal Jwt jwt) {
        return accountService.me(AuthenticatedUser.from(jwt).id());
    }
}
