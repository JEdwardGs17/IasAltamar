package com.iasaltamar.core.domain.errors;

/**
 * Business errors that abort a transfer and roll back its transaction. Business rejections that must be
 * stored (insufficient balance, daily limit...) are outcomes, not errors: see RejectionReason.
 */
public enum BusinessError {

    /** The account does not belong to the client, or does not exist: both answer the same, so no account is revealed. */
    UNAUTHORIZED_ACCOUNT,

    /** The Idempotency-Key was already used by the client with a different request. */
    IDEMPOTENCY_CONFLICT
}
