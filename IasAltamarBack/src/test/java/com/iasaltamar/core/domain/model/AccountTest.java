package com.iasaltamar.core.domain.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccountTest {

    private final Account account =
            new Account("4570018821", "C-1001", AccountType.SAVINGS, "Nómina", AccountStatus.ACTIVE, 7_250_000);

    @Test
    void debitAndCreditReturnNewAccountsWithoutChangingTheOriginal() {
        assertThat(account.debit(250_000).balance()).isEqualTo(7_000_000);
        assertThat(account.credit(250_000).balance()).isEqualTo(7_500_000);
        assertThat(account.balance()).isEqualTo(7_250_000);
    }

    @Test
    void debitAboveTheBalanceFails() {
        assertThatThrownBy(() -> account.debit(7_250_001)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void onlyActiveAccountsAreAvailable() {
        Account blocked = new Account("4570041952", "C-3003", AccountType.SAVINGS, "Ahorro", AccountStatus.BLOCKED, 0);

        assertThat(account.isAvailable()).isTrue();
        assertThat(blocked.isAvailable()).isFalse();
    }

    @Test
    void belongsOnlyToItsClient() {
        assertThat(account.belongsTo("C-1001")).isTrue();
        assertThat(account.belongsTo("C-2002")).isFalse();
    }
}
