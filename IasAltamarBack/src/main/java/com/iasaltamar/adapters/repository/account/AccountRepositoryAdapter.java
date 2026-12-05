package com.iasaltamar.adapters.repository.account;

import com.iasaltamar.core.domain.model.Account;
import com.iasaltamar.core.ports.output.AccountGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
@RequiredArgsConstructor
public class AccountRepositoryAdapter implements AccountGateway {

    private final AccountRepository accountRepository;

    @Override
    public Flux<Account> lockForTransfer(String clientId, String destinationAccount) {
        return accountRepository.lockForTransfer(clientId, destinationAccount)
                .map(AccountEntity::toDomain);
    }

    @Override
    public Mono<Void> updateBalance(Account account) {
        return accountRepository.updateBalance(account.number(), account.balance())
                .flatMap(updated -> updated == 1
                        ? Mono.<Void>empty()
                        : Mono.error(new IllegalStateException("Account to update was not found")));
    }
}
