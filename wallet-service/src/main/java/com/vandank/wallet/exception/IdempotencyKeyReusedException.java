package com.vandank.wallet.exception;

/** The same Idempotency-Key was sent again, but with a different request payload. */
public class IdempotencyKeyReusedException extends RuntimeException {

    public IdempotencyKeyReusedException(String key) {
        super("Idempotency-Key '" + key + "' was already used for a different request");
    }
}
