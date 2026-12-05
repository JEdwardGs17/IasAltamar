package com.iasaltamar.core.ports.output;

import com.iasaltamar.core.domain.model.Transfer;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.UUID;

public interface TransferGateway {

    /** Stores the transfer and returns it with the id assigned by the database. */
    Mono<Transfer> save(Transfer transfer);

    Mono<Transfer> findByIdempotencyKey(String clientId, UUID idempotencyKey);

    /** Sum of the client's applied transfers created in [from, to). */
    Mono<Long> sumAppliedAmount(String clientId, Instant from, Instant to);
}
