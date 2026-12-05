package com.iasaltamar.integration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.containers.PostgreSQLContainer;

import java.time.Instant;

/**
 * Runs the whole application against a real PostgreSQL (Testcontainers): the only way to prove row
 * locks, the unique idempotency index and the SQL of the daily limit. Every test starts from the seed
 * data of the assignment, at 2026-12-03T15:04:05Z (10:04 in Colombia).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresIntegrationTest.ClockConfig.class)
public abstract class PostgresIntegrationTest {

    protected static final Instant NOW = Instant.parse("2026-12-03T15:04:05Z");

    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.flyway.url", POSTGRES::getJdbcUrl);
        registry.add("spring.flyway.user", POSTGRES::getUsername);
        registry.add("spring.flyway.password", POSTGRES::getPassword);
        registry.add("spring.flyway.clean-disabled", () -> "false");
        registry.add("altamar.database.host", POSTGRES::getHost);
        registry.add("altamar.database.port", () -> POSTGRES.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT));
        registry.add("altamar.database.name", POSTGRES::getDatabaseName);
        registry.add("altamar.database.username", POSTGRES::getUsername);
        registry.add("altamar.database.password", POSTGRES::getPassword);
    }

    @Autowired
    protected WebTestClient client;

    @Autowired
    protected DatabaseClient database;

    @Autowired
    protected MutableClock clock;

    @Autowired
    private Flyway flyway;

    @BeforeEach
    void resetDatabase() {
        flyway.clean();
        flyway.migrate();
        clock.set(NOW);
    }

    protected long balance(String accountNumber) {
        return database.sql("SELECT balance FROM accounts WHERE number = :number")
                .bind("number", accountNumber)
                .map(row -> row.get("balance", Long.class))
                .one()
                .block();
    }

    protected long count(String sqlCondition) {
        return database.sql("SELECT count(*) FROM transfers WHERE " + sqlCondition)
                .map(row -> row.get(0, Long.class))
                .one()
                .block();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ClockConfig {

        @Bean
        @Primary
        MutableClock mutableClock() {
            return new MutableClock();
        }
    }
}
