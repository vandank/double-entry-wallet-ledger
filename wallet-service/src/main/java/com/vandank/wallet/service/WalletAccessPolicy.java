package com.vandank.wallet.service;

import java.util.UUID;

import org.springframework.stereotype.Service;

import com.vandank.wallet.exception.WalletNotFoundException;
import com.vandank.wallet.security.AuthenticatedUser;

/**
 * Ownership rules ("authorization on data", on top of the URL rules in SecurityConfig):
 * <ul>
 *   <li>moving money OUT of / INTO a wallet via deposit/withdrawal/transfer-source: owner only;</li>
 *   <li>reading a wallet or its statement: owner or ADMIN.</li>
 * </ul>
 * A wallet you may not access is reported as 404, not 403, so the API never confirms that
 * someone else's wallet id exists (no enumeration). Checks run BEFORE any row lock is taken,
 * so a stranger can't make a victim's wallet wait on locks.
 */
@Service
public class WalletAccessPolicy {

    private final WalletOwnerLookup owners;

    public WalletAccessPolicy(WalletOwnerLookup owners) {
        this.owners = owners;
    }

    public void requireOwner(UUID walletId, AuthenticatedUser caller) {
        boolean isOwner = owners.ownerOf(walletId).map(caller.id()::equals).orElse(false);
        if (!isOwner) {
            throw new WalletNotFoundException(walletId);
        }
    }

    public void requireOwnerOrAdmin(UUID walletId, AuthenticatedUser caller) {
        if (!caller.admin()) {
            requireOwner(walletId, caller);
        }
    }
}
