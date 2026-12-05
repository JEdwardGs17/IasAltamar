package com.iasaltamar.core.usecase.transfer;

import com.iasaltamar.core.domain.dto.TransferResult;
import com.iasaltamar.core.domain.dto.TransferView;
import com.iasaltamar.core.domain.errors.BusinessError;
import com.iasaltamar.core.domain.errors.BusinessException;
import com.iasaltamar.core.domain.model.Account;
import com.iasaltamar.core.domain.model.OperatingDay;
import com.iasaltamar.core.domain.model.Transfer;
import com.iasaltamar.core.domain.model.TransferRequest;
import com.iasaltamar.core.domain.rule.TransferContext;
import com.iasaltamar.core.domain.rule.TransferRules;
import com.iasaltamar.core.ports.input.TransferUseCase;
import com.iasaltamar.core.ports.output.AccountGateway;
import com.iasaltamar.core.ports.output.TransactionGateway;
import com.iasaltamar.core.ports.output.TransferGateway;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

/**
 * Everything runs in one transaction, after locking the client's accounts:
 * <ol>
 *     <li>authorize: the source account must belong to the client (403 otherwise);</li>
 *     <li>idempotency: a known key returns the original outcome, or a conflict if the data differs;</li>
 *     <li>rules: the first violated rule rejects the transfer, which is stored without moving money;</li>
 *     <li>apply: debit, credit and store the transfer.</li>
 * </ol>
 * The lock makes a retry wait for the original attempt, so it always finds its key already stored.
 */
@RequiredArgsConstructor
public class TransferUseCaseImpl implements TransferUseCase {

    private final AccountGateway accountGateway;
    private final TransferGateway transferGateway;
    private final TransactionGateway transactionGateway;
    private final TransferRules rules;
    private final Clock clock;

    @Override
    public Mono<TransferResult> transfer(TransferRequest request) {
        Mono<TransferResult> operation = accountGateway
                .lockForTransfer(request.clientId(), request.destinationAccount())
                .collectMap(Account::number)
                .flatMap(accounts -> {
                    Account source = authorizedSource(request, accounts);
                    Account destination = accounts.get(request.destinationAccount());
                    boolean ownDestination = destination != null && destination.belongsTo(request.clientId());
                    return findOriginalOutcome(request, ownDestination)
                            .switchIfEmpty(Mono.defer(() -> process(request, source, destination, ownDestination)));
                });
        return transactionGateway.inTransaction(operation);
    }

    private static Account authorizedSource(TransferRequest request, Map<String, Account> accounts) {
        Account source = accounts.get(request.sourceAccount());
        if (source == null || !source.belongsTo(request.clientId())) {
            throw new BusinessException(BusinessError.UNAUTHORIZED_ACCOUNT);
        }
        return source;
    }

    private Mono<TransferResult> findOriginalOutcome(TransferRequest request, boolean ownDestination) {
        return transferGateway.findByIdempotencyKey(request.clientId(), request.idempotencyKey())
                .map(original -> {
                    if (!original.isSameIntentionAs(request)) {
                        throw new BusinessException(BusinessError.IDEMPOTENCY_CONFLICT);
                    }
                    return TransferResult.replayed(TransferView.of(original, ownDestination));
                });
    }

    private Mono<TransferResult> process(TransferRequest request, Account source, Account destination,
                                         boolean ownDestination) {
        Instant now = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        OperatingDay today = OperatingDay.containing(now);
        return transferGateway.sumAppliedAmount(request.clientId(), today.start(), today.end())
                .map(appliedToday -> new TransferContext(request, source, destination, appliedToday))
                .flatMap(context -> rules.firstViolation(context)
                        .map(reason -> transferGateway.save(Transfer.rejected(request, reason, now)))
                        .orElseGet(() -> apply(request, source, destination, now)))
                .map(saved -> TransferResult.processed(TransferView.of(saved, ownDestination)));
    }

    private Mono<Transfer> apply(TransferRequest request, Account source, Account destination, Instant now) {
        return accountGateway.updateBalance(source.debit(request.amount()))
                .then(accountGateway.updateBalance(destination.credit(request.amount())))
                .then(transferGateway.save(Transfer.applied(request, now)));
    }
}
