package com.iasaltamar.core.domain.rule;

import com.iasaltamar.core.domain.model.RejectionReason;

import java.util.Optional;

public class SameAccountRule implements TransferRule {

    @Override
    public Optional<RejectionReason> evaluate(TransferContext context) {
        boolean same = context.request().sourceAccount().equals(context.request().destinationAccount());
        return same ? Optional.of(RejectionReason.SAME_ACCOUNT) : Optional.empty();
    }
}
