package com.iasaltamar.core.domain.rule;

import com.iasaltamar.core.domain.model.RejectionReason;

import java.util.Optional;

/**
 * A missing destination is reported as unavailable, never as "not found", so the API does not
 * reveal which account numbers exist.
 */
public class DestinationAccountAvailableRule implements TransferRule {

    @Override
    public Optional<RejectionReason> evaluate(TransferContext context) {
        boolean available = context.destination() != null && context.destination().isAvailable();
        return available ? Optional.empty() : Optional.of(RejectionReason.DESTINATION_ACCOUNT_UNAVAILABLE);
    }
}
