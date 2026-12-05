package com.iasaltamar.core.domain.dto;

import com.iasaltamar.core.domain.model.Transfer;
import com.iasaltamar.core.domain.model.TransferRequest;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class TransferViewTest {

    private final Transfer transfer = Transfer.applied(
            new TransferRequest("C-1001", UUID.randomUUID(), "4570018821", "4570033307", 250_000, null),
            Instant.parse("2026-12-03T15:04:05Z"));

    @Test
    void masksAThirdPartyDestinationLeavingTheLastFourDigits() {
        assertThat(TransferView.of(transfer, false).destinationAccount()).isEqualTo("XXXXXX3307");
    }

    @Test
    void showsTheClientsOwnDestinationInFull() {
        assertThat(TransferView.of(transfer, true).destinationAccount()).isEqualTo("4570033307");
    }

    @Test
    void neverMasksTheSourceAccountOfTheClient() {
        assertThat(TransferView.of(transfer, false).sourceAccount()).isEqualTo("4570018821");
    }
}
