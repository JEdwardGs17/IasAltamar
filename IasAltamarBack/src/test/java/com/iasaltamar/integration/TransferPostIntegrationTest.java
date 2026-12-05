package com.iasaltamar.integration;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class TransferPostIntegrationTest extends PostgresIntegrationTest {

    private static final String TRANSFERS = "/v1/transferencias";

    @LocalServerPort
    private int port;

    @Nested
    class AppliedTransfer {

        @Test
        void respondsWithTheContractReceiptAndMovesTheMoney() {
            post("C-1001", UUID.randomUUID(), body("4570018821", "4570033307", 250000, "Arriendo diciembre"))
                    .expectStatus().isCreated()
                    .expectHeader().valueEquals("Cache-Control", "no-store")
                    .expectBody().json("""
                            {"id":"T-0007","estado":"APLICADA","cuentaOrigen":"4570018821",
                             "cuentaDestino":"XXXXXX3307","monto":250000,"creadaEn":"2026-12-03T15:04:05Z"}
                            """, true);

            assertThat(balance("4570018821")).isEqualTo(7_000_000);
            assertThat(balance("4570033307")).isEqualTo(890_000);
        }

        @Test
        void showsTheClientsOwnDestinationInFull() {
            post("C-1001", UUID.randomUUID(), body("4570018821", "4570026134", 100000, null))
                    .expectStatus().isCreated()
                    .expectBody().jsonPath("$.cuentaDestino").isEqualTo("4570026134");
        }
    }

    @Nested
    class Idempotency {

        @Test
        void repeatedIntentionReturnsTheOriginalReceiptAndAppliesOnce() {
            UUID key = UUID.randomUUID();
            String body = body("4570018821", "4570033307", 250000, "Arriendo diciembre");

            byte[] original = post("C-1001", key, body).expectStatus().isCreated()
                    .expectBody().returnResult().getResponseBody();
            clock.set(NOW.plusSeconds(30));
            byte[] repeated = post("C-1001", key, body).expectStatus().isOk()
                    .expectBody().returnResult().getResponseBody();

            assertThat(repeated).isEqualTo(original);
            assertThat(balance("4570018821")).isEqualTo(7_000_000);
            assertThat(count("idempotency_key = '" + key + "'")).isEqualTo(1);
        }

        @Test
        void reusedKeyWithAnotherBodyIsAConflict() {
            UUID key = UUID.randomUUID();
            post("C-1001", key, body("4570018821", "4570033307", 250000, null)).expectStatus().isCreated();

            post("C-1001", key, body("4570018821", "4570033307", 260000, null))
                    .expectStatus().isEqualTo(409)
                    .expectBody().jsonPath("$.codigo").isEqualTo("IDEMPOTENCIA_CONFLICTO");
            assertThat(balance("4570018821")).isEqualTo(7_000_000);
        }

        @Test
        void keysAreScopedToTheClient() {
            UUID key = UUID.randomUUID();
            post("C-1001", key, body("4570018821", "4570033307", 250000, null)).expectStatus().isCreated();

            post("C-2002", key, body("4570033307", "4570018821", 1000, null)).expectStatus().isCreated();
        }

        @Test
        void repeatedRejectedIntentionGetsTheSameRejection() {
            UUID key = UUID.randomUUID();
            String body = body("4570026134", "4570033307", 2000000, null);

            post("C-1001", key, body).expectStatus().isEqualTo(422);
            post("C-1001", key, body).expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.codigo").isEqualTo("SALDO_INSUFICIENTE");
            assertThat(count("idempotency_key = '" + key + "'")).isEqualTo(1);
        }

        @Test
        void concurrentRetriesOfTheSameIntentionApplyItOnce() {
            UUID key = UUID.randomUUID();
            String body = body("4570018821", "4570033307", 250000, null);

            List<Integer> statuses = concurrently(10, i -> key, i -> body, i -> "C-1001");

            assertThat(statuses).containsOnly(201, 200).containsOnlyOnce(201);
            assertThat(count("idempotency_key = '" + key + "'")).isEqualTo(1);
            assertThat(balance("4570018821")).isEqualTo(7_000_000);
        }
    }

    @Nested
    class BusinessRules {

        @ParameterizedTest(name = "{3}")
        @CsvSource({
                "4570018821, 4570018821, 1000,    MISMA_CUENTA",
                "4570018821, 4570041952, 1000,    CUENTA_DESTINO_NO_DISPONIBLE",
                "4570018821, 4570099999, 1000,    CUENTA_DESTINO_NO_DISPONIBLE",
                "4570026134, 4570033307, 1180001, SALDO_INSUFICIENTE"
        })
        void rejectionIsStoredWithoutChangingBalances(String source, String destination, long amount, String code) {
            long sourceBalance = balance(source);

            post("C-1001", UUID.randomUUID(), body(source, destination, amount, null))
                    .expectStatus().isEqualTo(422)
                    .expectBody().json("""
                            {"codigo":"%s","campos":[]}""".formatted(code));

            assertThat(balance(source)).isEqualTo(sourceBalance);
            assertThat(count("status = 'REJECTED'")).isEqualTo(2);
        }

        @Test
        void blockedSourceAccountIsUnavailable() {
            post("C-3003", UUID.randomUUID(), body("4570041952", "4570033307", 1000, null))
                    .expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.codigo").isEqualTo("CUENTA_ORIGEN_NO_DISPONIBLE");
        }

        @Test
        void dailyLimitAllowsFiveMillionAcrossAllAccountsOfTheClient() {
            post("C-1001", UUID.randomUUID(), body("4570018821", "4570033307", 3000000, null)).expectStatus().isCreated();
            post("C-1001", UUID.randomUUID(), body("4570026134", "4570033307", 1000000, null)).expectStatus().isCreated();
            post("C-1001", UUID.randomUUID(), body("4570018821", "4570033307", 1000000, null)).expectStatus().isCreated();

            post("C-1001", UUID.randomUUID(), body("4570018821", "4570033307", 1000, null))
                    .expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.codigo").isEqualTo("LIMITE_DIARIO_EXCEDIDO");
        }

        @Test
        void dailyLimitUsesTheColombianCalendarDay() {
            // 23:00 on December 1 in Colombia: T-0001, T-0002 and T-0003 already sum 5.1M that day.
            clock.set(Instant.parse("2026-12-02T04:00:00Z"));
            post("C-1001", UUID.randomUUID(), body("4570018821", "4570033307", 1000, null))
                    .expectStatus().isEqualTo(422);

            // 00:30 on December 2 in Colombia: only T-0006 (400,000) counts.
            clock.set(Instant.parse("2026-12-02T05:30:00Z"));
            post("C-1001", UUID.randomUUID(), body("4570018821", "4570033307", 3000000, null))
                    .expectStatus().isCreated();
        }

        @Test
        void concurrentTransfersFromBothChannelsNeverBreakBalanceOrDailyLimit() {
            // App and web portal at the same time: 16 transfers of 1M from both accounts of C-1001.
            List<Integer> statuses = concurrently(16, i -> UUID.randomUUID(),
                    i -> body(i % 4 == 0 ? "4570026134" : "4570018821", "4570033307", 1000000, null),
                    i -> "C-1001");

            assertThat(statuses).containsOnly(201, 422);
            assertThat(statuses.stream().filter(status -> status == 201)).hasSize(5);
            assertThat(balance("4570018821")).isNotNegative();
            assertThat(balance("4570026134")).isNotNegative();
            assertThat(balance("4570018821") + balance("4570026134")).isEqualTo(8_430_000 - 5_000_000);
            assertThat(balance("4570033307")).isEqualTo(640_000 + 5_000_000);
        }
    }

    @Nested
    class Authorization {

        @Test
        void missingClientIsUnauthenticated() {
            client.post().uri(TRANSFERS)
                    .header("Idempotency-Key", UUID.randomUUID().toString())
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body("4570018821", "4570033307", 1000, null))
                    .exchange()
                    .expectStatus().isUnauthorized()
                    .expectBody().jsonPath("$.codigo").isEqualTo("NO_AUTENTICADO");
        }

        @ParameterizedTest
        @CsvSource({"4570033307", "4570099999"})
        void sourceAccountMustBelongToTheClient(String source) {
            post("C-1001", UUID.randomUUID(), body(source, "4570026134", 1000, null))
                    .expectStatus().isForbidden()
                    .expectBody().json("""
                            {"codigo":"CUENTA_NO_AUTORIZADA","campos":[]}""");
            assertThat(balance("4570033307")).isEqualTo(640_000);
        }
    }

    @Nested
    class InvalidData {

        @Test
        void listsEveryInvalidField() {
            client.post().uri(TRANSFERS)
                    .header("X-Cliente-Id", "C-1001")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue("""
                            {"cuentaOrigen":"4570018821","cuentaDestino":"123","monto":500,"descripcion":"%s"}
                            """.formatted("x".repeat(61)))
                    .exchange()
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.codigo").isEqualTo("DATOS_INVALIDOS")
                    .jsonPath("$.campos[*].campo")
                    .isEqualTo(List.of("Idempotency-Key", "cuentaDestino", "monto", "descripcion"));
        }

        @ParameterizedTest
        @CsvSource(delimiter = '|', value = {
                "{\"cuentaOrigen\":\"4570018821\",\"cuentaDestino\":\"4570033307\",\"monto\":250000.5} | monto",
                "{\"cuentaOrigen\":\"4570018821\",\"cuentaDestino\":\"4570033307\",\"monto\":\"250000\"} | monto",
                "{\"cuentaOrigen\":\"4570018821\",\"cuentaDestino\":\"4570033307\",\"monto\": | cuerpo"
        })
        void unreadableValuesAreInvalidData(String json, String field) {
            post("C-1001", UUID.randomUUID(), json)
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.codigo").isEqualTo("DATOS_INVALIDOS")
                    .jsonPath("$.campos[0].campo").isEqualTo(field);
        }
    }

    private WebTestClient.ResponseSpec post(String clientId, UUID key, String body) {
        return client.post().uri(TRANSFERS)
                .header("X-Cliente-Id", clientId)
                .header("Idempotency-Key", key.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .exchange();
    }

    private List<Integer> concurrently(int requests, java.util.function.IntFunction<UUID> key,
                                       java.util.function.IntFunction<String> body,
                                       java.util.function.IntFunction<String> clientId) {
        WebClient webClient = WebClient.create("http://localhost:" + port);
        return Flux.range(0, requests)
                .flatMap(i -> webClient.post().uri(TRANSFERS)
                        .header("X-Cliente-Id", clientId.apply(i))
                        .header("Idempotency-Key", key.apply(i).toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(body.apply(i))
                        .exchangeToMono(response -> response.releaseBody()
                                .thenReturn(response.statusCode()))
                        .map(HttpStatusCode::value), requests)
                .collectList()
                .block();
    }

    private static String body(String source, String destination, long amount, String description) {
        return """
                {"cuentaOrigen":"%s","cuentaDestino":"%s","monto":%d%s}"""
                .formatted(source, destination, amount,
                        description == null ? "" : ",\"descripcion\":\"" + description + "\"");
    }
}
