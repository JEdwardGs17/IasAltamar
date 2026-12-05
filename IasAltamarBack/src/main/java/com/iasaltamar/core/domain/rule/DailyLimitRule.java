package com.iasaltamar.core.domain.rule;

import com.iasaltamar.core.domain.constants.TransferConstants;
import com.iasaltamar.core.domain.model.RejectionReason;

import java.util.Optional;

/**
 * The client may transfer up to the daily limit across all their accounts in one operating day.
 */
public class DailyLimitRule implements TransferRule {

    @Override
    public Optional<RejectionReason> evaluate(TransferContext context) {
        long total = context.appliedToday() + context.request().amount();
        return total > TransferConstants.DAILY_LIMIT
                ? Optional.of(RejectionReason.DAILY_LIMIT_EXCEEDED)
                : Optional.empty();
    }
}
