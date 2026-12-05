package com.iasaltamar.adapters.repository.account;

import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface AccountRepository extends ReactiveCrudRepository<AccountEntity, String> {

    /**
     * Rows are locked in account number order, so two transfers between the same clients in opposite
     * directions can never deadlock.
     */
    @Query("""
            SELECT number, client_id, type, alias, status, balance
            FROM accounts
            WHERE client_id = :clientId OR number = :destinationAccount
            ORDER BY number
            FOR UPDATE
            """)
    Flux<AccountEntity> lockForTransfer(String clientId, String destinationAccount);

    @Modifying
    @Query("UPDATE accounts SET balance = :balance WHERE number = :number")
    Mono<Integer> updateBalance(String number, long balance);
}
