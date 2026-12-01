package com.example.demo.api;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.demo.api.dto.MeResponse;
import com.example.demo.security.AuthenticatedUser;
import com.example.demo.service.AccountService;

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
