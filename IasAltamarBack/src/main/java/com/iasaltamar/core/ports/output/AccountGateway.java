package com.iasaltamar.core.ports.output;

import com.iasaltamar.core.domain.model.Account;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface AccountGateway {

    /**
     * Locks, until the transaction ends, every account of the client plus the destination account.
     * Locking all the client's accounts serializes their concurrent transfers (app and web portal),
     * so balance, daily limit and idempotency checks always see committed data.
     */
    Flux<Account> lockForTransfer(String clientId, String destinationAccount);

    Mono<Void> updateBalance(Account account);
}
