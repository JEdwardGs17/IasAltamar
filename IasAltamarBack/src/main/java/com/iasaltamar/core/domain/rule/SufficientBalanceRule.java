package com.iasaltamar.core.domain.rule;

import com.iasaltamar.core.domain.model.RejectionReason;

import java.util.Optional;

public class SufficientBalanceRule implements TransferRule {

    @Override
    public Optional<RejectionReason> evaluate(TransferContext context) {
        return context.source().canCover(context.request().amount())
                ? Optional.empty()
                : Optional.of(RejectionReason.INSUFFICIENT_BALANCE);
    }
}
