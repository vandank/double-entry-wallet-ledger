package com.vandank.wallet.api;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.vandank.wallet.api.dto.LoginRequest;
import com.vandank.wallet.api.dto.SignupRequest;
import com.vandank.wallet.api.dto.TokenResponse;
import com.vandank.wallet.api.dto.WalletResponse;
import com.vandank.wallet.security.TokenService;
import com.vandank.wallet.security.WalletUserDetails;
import com.vandank.wallet.service.AccountService;

import jakarta.validation.Valid;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Public endpoints: create an account, and exchange email + password for a JWT. */
@Tag(name = "Authentication", description = "Sign up and obtain a JWT access token")
@SecurityRequirements   // public endpoints: no token needed
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AccountService accountService;
    private final AuthenticationManager authenticationManager;
    private final TokenService tokenService;

    public AuthController(AccountService accountService, AuthenticationManager authenticationManager,
                          TokenService tokenService) {
        this.accountService = accountService;
        this.authenticationManager = authenticationManager;
        this.tokenService = tokenService;
    }

    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public WalletResponse signup(@Valid @RequestBody SignupRequest request) {
        return accountService.createAccount(request.email(), request.fullName(), request.password());
    }

    /**
     * AuthenticationManager -> DaoAuthenticationProvider -> loads the user by email and checks
     * the password with BCrypt. Wrong email OR password both throw BadCredentialsException (401).
     */
    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request) {
        Authentication auth = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(
                        request.email().trim().toLowerCase(), request.password()));
        return tokenService.issue((WalletUserDetails) auth.getPrincipal());
    }
}
