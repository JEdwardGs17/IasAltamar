package com.iasaltamar.core.domain.model;

/**
 * Bank account. Immutable: balance changes return a new instance.
 */
public record Account(
        String number,
        String clientId,
        AccountType type,
        String alias,
        AccountStatus status,
        long balance
) {

    public boolean belongsTo(String clientId) {
        return this.clientId.equals(clientId);
    }

    public boolean isAvailable() {
        return status == AccountStatus.ACTIVE;
    }

    public boolean canCover(long amount) {
        return balance >= amount;
    }

    public Account debit(long amount) {
        if (!canCover(amount)) {
            throw new IllegalStateException("Debit exceeds the balance of the account");
        }
        return withBalance(balance - amount);
    }

    public Account credit(long amount) {
        return withBalance(Math.addExact(balance, amount));
    }

    private Account withBalance(long newBalance) {
        return new Account(number, clientId, type, alias, status, newBalance);
    }
}
