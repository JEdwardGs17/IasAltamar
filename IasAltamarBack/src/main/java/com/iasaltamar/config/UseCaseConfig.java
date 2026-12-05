package com.iasaltamar.config;

import com.iasaltamar.core.domain.rule.TransferRules;
import com.iasaltamar.core.ports.input.TransferUseCase;
import com.iasaltamar.core.ports.output.AccountGateway;
import com.iasaltamar.core.ports.output.TransactionGateway;
import com.iasaltamar.core.ports.output.TransferGateway;
import com.iasaltamar.core.usecase.transfer.TransferUseCaseImpl;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Composition root of the core: use cases are plain Java, wired here without framework annotations.
 */
@Configuration
public class UseCaseConfig {

    /** Servers operate in UTC; tests replace the clock to control the operating day. */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    public TransferUseCase transferUseCase(AccountGateway accountGateway, TransferGateway transferGateway,
                                           TransactionGateway transactionGateway, Clock clock) {
        return new TransferUseCaseImpl(accountGateway, transferGateway, transactionGateway,
                TransferRules.standard(), clock);
    }
}
