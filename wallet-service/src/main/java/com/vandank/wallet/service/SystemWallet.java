package com.vandank.wallet.service;

import java.util.UUID;

/** The single SYSTEM wallet ("the outside world"), seeded by V2__seed_system_wallet.sql. */
public final class SystemWallet {

    public static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private SystemWallet() {
    }
}
