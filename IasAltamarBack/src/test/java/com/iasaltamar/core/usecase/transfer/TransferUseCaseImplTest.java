package com.iasaltamar.core.usecase.transfer;

import com.iasaltamar.core.domain.errors.BusinessError;
import com.iasaltamar.core.domain.errors.BusinessException;
import com.iasaltamar.core.domain.model.Account;
import com.iasaltamar.core.domain.model.AccountStatus;
import com.iasaltamar.core.domain.model.AccountType;
import com.iasaltamar.core.domain.model.RejectionReason;
import com.iasaltamar.core.domain.model.Transfer;
import com.iasaltamar.core.domain.model.TransferRequest;
import com.iasaltamar.core.domain.model.TransferStatus;
import com.iasaltamar.core.domain.rule.TransferRules;
import com.iasaltamar.core.ports.output.AccountGateway;
import com.iasaltamar.core.ports.output.TransactionGateway;
import com.iasaltamar.core.ports.output.TransferGateway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransferUseCaseImplTest {

    private static final Instant NOW = Instant.parse("2026-12-03T15:04:05.678Z");
    private static final Account SOURCE =
            new Account("4570018821", "C-1001", AccountType.SAVINGS, "Nómina", AccountStatus.ACTIVE, 7_250_000);
    private static final Account DESTINATION =
            new Account("4570033307", "C-2002", AccountType.SAVINGS, "Principal", AccountStatus.ACTIVE, 640_000);

    @Mock
    private AccountGateway accountGateway;
    @Mock
    private TransferGateway transferGateway;
    @Mock
    private TransactionGateway transactionGateway;

    private TransferUseCaseImpl useCase;
    private final TransferRequest request = new TransferRequest(
            "C-1001", UUID.randomUUID(), "4570018821", "4570033307", 250_000, "Arriendo diciembre");

    @BeforeEach
    void setUp() {
        useCase = new TransferUseCaseImpl(accountGateway, transferGateway, transactionGateway,
                TransferRules.standard(), Clock.fixed(NOW, ZoneOffset.UTC));
        when(transactionGateway.inTransaction(any())).thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(accountGateway.updateBalance(any())).thenReturn(Mono.empty());
        lenient().when(transferGateway.save(any()))
                .thenAnswer(invocation -> Mono.just(withId(invocation.getArgument(0))));
    }

    @Test
    void appliesTransferDebitingSourceAndCreditingDestination() {
        lockedAccounts(SOURCE, DESTINATION);
        noPreviousIntention();
        appliedToday(0);

        StepVerifier.create(useCase.transfer(request))
                .assertNext(result -> {
                    assertThat(result.replayed()).isFalse();
                    assertThat(result.transfer().status()).isEqualTo(TransferStatus.APPLIED);
                    assertThat(result.transfer().destinationAccount()).isEqualTo("XXXXXX3307");
                    assertThat(result.transfer().createdAt()).isEqualTo(Instant.parse("2026-12-03T15:04:05Z"));
                })
                .verifyComplete();

        verify(accountGateway).updateBalance(SOURCE.debit(250_000));
        verify(accountGateway).updateBalance(DESTINATION.credit(250_000));
    }

    @Test
    void sumsTheDailyLimitOverTheColombianDay() {
        lockedAccounts(SOURCE, DESTINATION);
        noPreviousIntention();
        appliedToday(0);

        useCase.transfer(request).block();

        verify(transferGateway).sumAppliedAmount("C-1001",
                Instant.parse("2026-12-03T05:00:00Z"), Instant.parse("2026-12-04T05:00:00Z"));
    }

    @Test
    void storesRejectedTransferWithoutMovingMoney() {
        lockedAccounts(SOURCE, DESTINATION);
        noPreviousIntention();
        appliedToday(4_900_000);

        StepVerifier.create(useCase.transfer(request))
                .assertNext(result -> {
                    assertThat(result.transfer().status()).isEqualTo(TransferStatus.REJECTED);
                    assertThat(result.transfer().rejectionReason()).isEqualTo(RejectionReason.DAILY_LIMIT_EXCEEDED);
                })
                .verifyComplete();

        verify(accountGateway, never()).updateBalance(any());
    }

    @Test
    void rejectsSourceAccountOfAnotherClient() {
        Account foreignSource = new Account("4570018821", "C-2002", AccountType.SAVINGS, "x", AccountStatus.ACTIVE, 1);
        lockedAccounts(foreignSource, DESTINATION);

        StepVerifier.create(useCase.transfer(request))
                .verifyErrorMatches(error -> isBusinessError(error, BusinessError.UNAUTHORIZED_ACCOUNT));

        verify(transferGateway, never()).save(any());
    }

    @Test
    void repeatedIntentionReturnsTheOriginalOutcome() {
        lockedAccounts(SOURCE, DESTINATION);
        Transfer original = withId(Transfer.applied(request, Instant.parse("2026-12-03T15:00:00Z")));
        when(transferGateway.findByIdempotencyKey("C-1001", request.idempotencyKey())).thenReturn(Mono.just(original));

        StepVerifier.create(useCase.transfer(request))
                .assertNext(result -> {
                    assertThat(result.replayed()).isTrue();
                    assertThat(result.transfer().id()).isEqualTo("T-0007");
                    assertThat(result.transfer().createdAt()).isEqualTo(original.createdAt());
                })
                .verifyComplete();

        verify(transferGateway, never()).save(any());
        verify(accountGateway, never()).updateBalance(any());
    }

    @Test
    void reusedKeyWithDifferentDataIsAConflict() {
        lockedAccounts(SOURCE, DESTINATION);
        TransferRequest otherAmount = new TransferRequest("C-1001", request.idempotencyKey(), "4570018821",
                "4570033307", 999_000, "Arriendo diciembre");
        when(transferGateway.findByIdempotencyKey("C-1001", request.idempotencyKey()))
                .thenReturn(Mono.just(withId(Transfer.applied(otherAmount, NOW))));

        StepVerifier.create(useCase.transfer(request))
                .verifyErrorMatches(error -> isBusinessError(error, BusinessError.IDEMPOTENCY_CONFLICT));

        verify(transferGateway, never()).save(any());
    }

    @Test
    void storesTheIdempotencyKeyAndRequestHashWithTheTransfer() {
        lockedAccounts(SOURCE, DESTINATION);
        noPreviousIntention();
        appliedToday(0);

        useCase.transfer(request).block();

        ArgumentCaptor<Transfer> saved = ArgumentCaptor.forClass(Transfer.class);
        verify(transferGateway).save(saved.capture());
        assertThat(saved.getValue().idempotencyKey()).isEqualTo(request.idempotencyKey());
        assertThat(saved.getValue().requestHash()).isEqualTo(request.hash());
    }

    private static boolean isBusinessError(Throwable error, BusinessError expected) {
        return error instanceof BusinessException business && business.getError() == expected;
    }

    private void lockedAccounts(Account... accounts) {
        when(accountGateway.lockForTransfer("C-1001", "4570033307")).thenReturn(Flux.just(accounts));
    }

    private void noPreviousIntention() {
        when(transferGateway.findByIdempotencyKey(eq("C-1001"), any())).thenReturn(Mono.empty());
    }

    private void appliedToday(long amount) {
        when(transferGateway.sumAppliedAmount(eq("C-1001"), any(), any())).thenReturn(Mono.just(amount));
    }

    private static Transfer withId(Transfer transfer) {
        return new Transfer("T-0007", transfer.clientId(), transfer.sourceAccount(), transfer.destinationAccount(),
                transfer.amount(), transfer.description(), transfer.status(), transfer.rejectionReason(),
                transfer.createdAt(), transfer.idempotencyKey(), transfer.requestHash());
    }
}
