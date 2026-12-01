package com.vandank.wallet.api.dto;

/** OAuth2-style token response: send it back as "Authorization: Bearer {accessToken}". */
public record TokenResponse(String accessToken, String tokenType, long expiresIn) {
}
