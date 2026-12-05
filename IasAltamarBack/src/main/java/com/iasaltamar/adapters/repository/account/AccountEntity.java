package com.iasaltamar.adapters.repository.account;

import com.iasaltamar.core.domain.model.Account;
import com.iasaltamar.core.domain.model.AccountStatus;
import com.iasaltamar.core.domain.model.AccountType;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("accounts")
public record AccountEntity(
        @Id String number,
        String clientId,
        String type,
        String alias,
        String status,
        long balance
) {

    public Account toDomain() {
        return new Account(number, clientId, AccountType.valueOf(type), alias, AccountStatus.valueOf(status), balance);
    }
}
