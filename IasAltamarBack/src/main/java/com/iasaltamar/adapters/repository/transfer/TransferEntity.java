package com.iasaltamar.adapters.repository.transfer;

import com.iasaltamar.core.domain.model.RejectionReason;
import com.iasaltamar.core.domain.model.Transfer;
import com.iasaltamar.core.domain.model.TransferStatus;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * The id is null for a new transfer: the database assigns it (T-0007, T-0008, ...).
 */
@Table("transfers")
public record TransferEntity(
        @Id String id,
        String clientId,
        String sourceAccount,
        String destinationAccount,
        long amount,
        String description,
        String status,
        String rejectionReason,
        Instant createdAt,
        UUID idempotencyKey,
        String requestHash
) {

    public static TransferEntity fromDomain(Transfer transfer) {
        return new TransferEntity(transfer.id(), transfer.clientId(), transfer.sourceAccount(),
                transfer.destinationAccount(), transfer.amount(), transfer.description(), transfer.status().name(),
                transfer.rejectionReason() == null ? null : transfer.rejectionReason().name(),
                transfer.createdAt(), transfer.idempotencyKey(), transfer.requestHash());
    }

    public Transfer toDomain() {
        return new Transfer(id, clientId, sourceAccount, destinationAccount, amount, description,
                TransferStatus.valueOf(status),
                rejectionReason == null ? null : RejectionReason.valueOf(rejectionReason),
                createdAt, idempotencyKey, requestHash);
    }
}
