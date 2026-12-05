package com.iasaltamar.core.domain.rule;

import com.iasaltamar.core.domain.model.RejectionReason;

import java.util.List;
import java.util.Optional;

/**
 * Ordered set of rules (Composite). The first violated rule decides the rejection reason, so the
 * order is part of the contract: structural checks first, money checks last.
 */
public class TransferRules {

    private final List<TransferRule> rules;

    public TransferRules(List<TransferRule> rules) {
        this.rules = List.copyOf(rules);
    }

    public static TransferRules standard() {
        return new TransferRules(List.of(
                new SameAccountRule(),
                new SourceAccountAvailableRule(),
                new DestinationAccountAvailableRule(),
                new SufficientBalanceRule(),
                new DailyLimitRule()));
    }

    public Optional<RejectionReason> firstViolation(TransferContext context) {
        return rules.stream()
                .map(rule -> rule.evaluate(context))
                .flatMap(Optional::stream)
                .findFirst();
    }
}
