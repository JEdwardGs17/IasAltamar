package com.iasaltamar.core.domain.rule;

import com.iasaltamar.core.domain.model.RejectionReason;

import java.util.Optional;

public class SourceAccountAvailableRule implements TransferRule {

    @Override
    public Optional<RejectionReason> evaluate(TransferContext context) {
        return context.source().isAvailable()
                ? Optional.empty()
                : Optional.of(RejectionReason.SOURCE_ACCOUNT_UNAVAILABLE);
    }
}
