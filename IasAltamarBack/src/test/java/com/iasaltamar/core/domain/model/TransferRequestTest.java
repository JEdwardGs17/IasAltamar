package com.iasaltamar.core.domain.model;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class TransferRequestTest {

    private static final UUID KEY = UUID.randomUUID();

    @Test
    void sameContentHasTheSameHashWhateverTheKey() {
        TransferRequest original = request(KEY, 250_000, "Arriendo diciembre");
        TransferRequest retry = request(UUID.randomUUID(), 250_000, "Arriendo diciembre");

        assertThat(retry.hash()).isEqualTo(original.hash()).hasSize(64);
    }

    @Test
    void anyChangeOfContentChangesTheHash() {
        String original = request(KEY, 250_000, "Arriendo diciembre").hash();

        assertThat(request(KEY, 250_001, "Arriendo diciembre").hash()).isNotEqualTo(original);
        assertThat(request(KEY, 250_000, "Arriendo enero").hash()).isNotEqualTo(original);
        assertThat(request(KEY, 250_000, null).hash()).isNotEqualTo(original);
    }

    private static TransferRequest request(UUID key, long amount, String description) {
        return new TransferRequest("C-1001", key, "4570018821", "4570033307", amount, description);
    }
}
