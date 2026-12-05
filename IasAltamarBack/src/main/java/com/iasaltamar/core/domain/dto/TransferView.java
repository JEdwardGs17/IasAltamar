package com.iasaltamar.core.domain.dto;

import com.iasaltamar.core.domain.model.RejectionReason;
import com.iasaltamar.core.domain.model.Transfer;
import com.iasaltamar.core.domain.model.TransferStatus;

import java.time.Instant;

/**
 * Transfer as it may leave the server: a third-party destination account is always masked.
 * Built only through {@link #of}, so no adapter can expose a full third-party number.
 */
public record TransferView(
        String id,
        TransferStatus status,
        RejectionReason rejectionReason,
        String sourceAccount,
        String destinationAccount,
        long amount,
        String description,
        Instant createdAt
) {

    private static final int VISIBLE_DIGITS = 4;

    public static TransferView of(Transfer transfer, boolean destinationOwnedByClient) {
        String destination = destinationOwnedByClient
                ? transfer.destinationAccount()
                : mask(transfer.destinationAccount());
        return new TransferView(transfer.id(), transfer.status(), transfer.rejectionReason(),
                transfer.sourceAccount(), destination, transfer.amount(), transfer.description(),
                transfer.createdAt());
    }

    public boolean isApplied() {
        return status == TransferStatus.APPLIED;
    }

    /** 4570033307 becomes XXXXXX3307. */
    static String mask(String accountNumber) {
        int hidden = accountNumber.length() - VISIBLE_DIGITS;
        return "X".repeat(hidden) + accountNumber.substring(hidden);
    }
}
