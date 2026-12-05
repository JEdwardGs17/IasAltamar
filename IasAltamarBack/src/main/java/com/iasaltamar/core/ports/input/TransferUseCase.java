package com.iasaltamar.core.ports.input;

import com.iasaltamar.core.domain.dto.TransferResult;
import com.iasaltamar.core.domain.model.TransferRequest;
import reactor.core.publisher.Mono;

public interface TransferUseCase {

    /**
     * Applies or rejects the transfer exactly once per Idempotency-Key. Repeating the same intention
     * returns the original outcome; reusing the key with different data fails with a conflict.
     */
    Mono<TransferResult> transfer(TransferRequest request);
}
