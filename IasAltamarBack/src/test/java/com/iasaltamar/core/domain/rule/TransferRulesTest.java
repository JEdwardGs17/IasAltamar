package com.iasaltamar.core.domain.rule;

import com.iasaltamar.core.domain.model.Account;
import com.iasaltamar.core.domain.model.AccountStatus;
import com.iasaltamar.core.domain.model.AccountType;
import com.iasaltamar.core.domain.model.RejectionReason;
import com.iasaltamar.core.domain.model.TransferRequest;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class TransferRulesTest {

    private static final Account SOURCE = account("4570018821", "C-1001", AccountStatus.ACTIVE, 7_250_000);
    private static final Account DESTINATION = account("4570033307", "C-2002", AccountStatus.ACTIVE, 640_000);

    private final TransferRules rules = TransferRules.standard();

    @Test
    void validTransferViolatesNoRule() {
        assertThat(rules.firstViolation(context(SOURCE, DESTINATION, 250_000, 0))).isEmpty();
    }

    @Test
    void rejectsTransferToTheSameAccount() {
        TransferContext context = new TransferContext(request("4570018821", "4570018821", 1_000), SOURCE, SOURCE, 0);

        assertThat(rules.firstViolation(context)).contains(RejectionReason.SAME_ACCOUNT);
    }

    @Test
    void rejectsBlockedSourceAccount() {
        Account blocked = account("4570041952", "C-3003", AccountStatus.BLOCKED, 2_000_000);

        assertThat(rules.firstViolation(context(blocked, DESTINATION, 1_000, 0)))
                .contains(RejectionReason.SOURCE_ACCOUNT_UNAVAILABLE);
    }

    @Test
    void rejectsBlockedOrMissingDestinationAccount() {
        Account blocked = account("4570041952", "C-3003", AccountStatus.BLOCKED, 2_000_000);

        assertThat(rules.firstViolation(context(SOURCE, blocked, 1_000, 0)))
                .contains(RejectionReason.DESTINATION_ACCOUNT_UNAVAILABLE);
        assertThat(rules.firstViolation(context(SOURCE, null, 1_000, 0)))
                .contains(RejectionReason.DESTINATION_ACCOUNT_UNAVAILABLE);
    }

    @Test
    void rejectsAmountAboveTheBalance() {
        Account poor = account("4570057486", "C-3003", AccountStatus.ACTIVE, 15_400);

        assertThat(rules.firstViolation(context(poor, DESTINATION, 15_401, 0)))
                .contains(RejectionReason.INSUFFICIENT_BALANCE);
        assertThat(rules.firstViolation(context(poor, DESTINATION, 15_400, 0))).isEmpty();
    }

    @Test
    void dailyLimitAllowsUpToExactlyFiveMillion() {
        assertThat(rules.firstViolation(context(SOURCE, DESTINATION, 1_000_000, 4_000_000))).isEmpty();
        assertThat(rules.firstViolation(context(SOURCE, DESTINATION, 1_000_001, 4_000_000)))
                .contains(RejectionReason.DAILY_LIMIT_EXCEEDED);
    }

    @Test
    void reportsTheFirstViolationInRuleOrder() {
        Account blockedAndPoor = account("4570041952", "C-3003", AccountStatus.BLOCKED, 0);

        assertThat(rules.firstViolation(context(blockedAndPoor, null, 3_000_000, 5_000_000)))
                .contains(RejectionReason.SOURCE_ACCOUNT_UNAVAILABLE);
    }

    private static TransferContext context(Account source, Account destination, long amount, long appliedToday) {
        String destinationNumber = destination == null ? "4570099999" : destination.number();
        return new TransferContext(request(source.number(), destinationNumber, amount), source, destination, appliedToday);
    }

    private static TransferRequest request(String source, String destination, long amount) {
        return new TransferRequest("C-1001", UUID.randomUUID(), source, destination, amount, null);
    }

    private static Account account(String number, String clientId, AccountStatus status, long balance) {
        return new Account(number, clientId, AccountType.SAVINGS, "alias", status, balance);
    }
}
