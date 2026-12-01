package com.example.demo.api.dto;

import java.util.UUID;

import com.example.demo.user.Role;

/** The logged-in user's profile. walletId is null for ADMIN users (they have no wallet). */
public record MeResponse(UUID userId, String email, String fullName, Role role, UUID walletId) {
}
