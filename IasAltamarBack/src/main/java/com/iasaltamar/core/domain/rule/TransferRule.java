package com.iasaltamar.core.domain.rule;

import com.iasaltamar.core.domain.model.RejectionReason;

import java.util.Optional;

/**
 * One business rule of a transfer (Strategy). Returns the rejection reason when the rule is violated.
 */
@FunctionalInterface
public interface TransferRule {

    Optional<RejectionReason> evaluate(TransferContext context);
}
