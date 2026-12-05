package com.iasaltamar.core.domain.rule;

import com.iasaltamar.core.domain.model.Account;
import com.iasaltamar.core.domain.model.TransferRequest;

/**
 * Everything the business rules need, read while the accounts are locked.
 *
 * @param destination   null when the destination account does not exist
 * @param appliedToday  sum of the client's applied transfers in the current operating day
 */
public record TransferContext(TransferRequest request, Account source, Account destination, long appliedToday) {
}
