package com.iasaltamar.core.domain.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Debit to the source account and credit to the destination account in one operation.
 * Rejected transfers are kept with their reason for audit purposes.
 */
public record Transfer(
        String id,
        String clientId,
        String sourceAccount,
        String destinationAccount,
        long amount,
        String description,
        TransferStatus status,
        RejectionReason rejectionReason,
        Instant createdAt,
        UUID idempotencyKey,
        String requestHash
) {

    public static Transfer applied(TransferRequest request, Instant createdAt) {
        return from(request, TransferStatus.APPLIED, null, createdAt);
    }

    public static Transfer rejected(TransferRequest request, RejectionReason reason, Instant createdAt) {
        return from(request, TransferStatus.REJECTED, reason, createdAt);
    }

    public boolean isApplied() {
        return status == TransferStatus.APPLIED;
    }

    public boolean isSameIntentionAs(TransferRequest request) {
        return requestHash.equals(request.hash());
    }

    private static Transfer from(TransferRequest request, TransferStatus status, RejectionReason reason, Instant createdAt) {
        return new Transfer(null, request.clientId(), request.sourceAccount(), request.destinationAccount(),
                request.amount(), request.description(), status, reason, createdAt,
                request.idempotencyKey(), request.hash());
    }
}
